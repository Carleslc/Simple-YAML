package org.simpleyaml.utils;

import org.hamcrest.MatcherAssert;
import org.hamcrest.core.IsEqual;
import org.hamcrest.core.IsNull;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

class DumperBusTest {

    private static List<String> awaitAll(final DumperBus bus) throws IOException {
        final List<String> lines = new ArrayList<>();
        String line;
        while ((line = bus.await()) != null) {
            lines.add(line);
        }
        return lines;
    }

    @Test
    void awaitAllLines() throws IOException {
        final DumperBus bus = new DumperBus(writer -> {
            writer.write("first\n");
            writer.write("second");
            writer.write("\n");
            writer.write("last");
        });

        bus.dump();

        MatcherAssert.assertThat(
                "Wrong lines!",
                awaitAll(bus),
                new IsEqual<>(Arrays.asList("first", "second", "last"))
        );

        MatcherAssert.assertThat(
                "The end of the file must be returned again!",
                bus.await(),
                new IsNull<>()
        );
    }

    @Test
    void awaitBlankLines() throws IOException {
        final DumperBus bus = new DumperBus(writer -> {
            writer.write("first\n");
            writer.write("\n"); // blank line, like in a block scalar
            writer.write("second\nthird\r\n\nlast");
        });

        bus.dump();

        MatcherAssert.assertThat(
                "Blank lines and line breaks within a write must be lines!",
                awaitAll(bus),
                new IsEqual<>(Arrays.asList("first", "", "second", "third", "", "last"))
        );
    }

    @Test
    void awaitDoesNotEndBeforeTheSourceFinishes() throws IOException {
        final Thread consumer = Thread.currentThread();

        // The source starts dumping while the consumer is awaiting the first line with an empty queue
        final DumperBus bus = new DumperBus(writer -> {
            sleep(50);
            writer.write("first\n");
            writer.write("last\n");
        }) {
            @Override
            protected boolean isClosed() {
                if (Thread.currentThread() == consumer) {
                    // The consumer is paused until the source has dumped all the lines and closed the bus
                    sleep(300);
                }
                return super.isClosed();
            }
        };

        bus.dump();

        MatcherAssert.assertThat(
                "Lines are lost if the end of the file is reached before the source finishes!",
                awaitAll(bus),
                new IsEqual<>(Arrays.asList("first", "last"))
        );
    }

    @Test
    void awaitSourceError() throws IOException {
        final DumperBus bus = new DumperBus(writer -> {
            writer.write("first\n");
            throw new IOException("Source error");
        });

        bus.dump();

        MatcherAssert.assertThat(
                "Wrong first line!",
                bus.await(),
                new IsEqual<>("first")
        );

        final IOException error = Assertions.assertThrows(IOException.class, bus::await,
                "A source error must not be an incomplete dump without errors!");

        MatcherAssert.assertThat(
                "Wrong source error!",
                error.getCause().getMessage(),
                new IsEqual<>("Source error")
        );
    }

    @Test
    void interruptedProducerReportsFailureEvenWithFullQueue() {
        Assertions.assertTimeoutPreemptively(Duration.ofSeconds(5), () -> {
            final CountDownLatch interrupted = new CountDownLatch(1);
            final DumperBus bus = new DumperBus(writer -> {
                writer.write("first\n");
                Thread.currentThread().interrupt();
                interrupted.countDown();
                writer.write("second\n");
            }, 1);
            bus.dump();
            interrupted.await();
            Assertions.assertEquals("first", bus.await());
            final IOException failure = Assertions.assertThrows(IOException.class, bus::await);
            Assertions.assertInstanceOf(InterruptedIOException.class, failure.getCause());
            Assertions.assertNull(bus.await());
        });
    }

    @Test
    void interruptedConsumerCancelsProducer() throws Exception {
        final CountDownLatch started = new CountDownLatch(1);
        final CountDownLatch stopped = new CountDownLatch(1);
        final DumperBus bus = new DumperBus(writer -> {
            try {
                writer.write("first\n");
                started.countDown();
                writer.write("second\n");
            } finally {
                stopped.countDown();
            }
        }, 1);
        bus.dump();
        Assertions.assertTrue(started.await(5, TimeUnit.SECONDS));
        Thread.currentThread().interrupt();
        try {
            Assertions.assertThrows(InterruptedIOException.class, bus::await);
            Assertions.assertTrue(Thread.currentThread().isInterrupted());
        } finally {
            Thread.interrupted();
        }
        Assertions.assertTrue(stopped.await(5, TimeUnit.SECONDS));
    }

    private static void sleep(final long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
