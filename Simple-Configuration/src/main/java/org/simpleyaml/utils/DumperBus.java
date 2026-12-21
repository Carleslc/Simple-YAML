package org.simpleyaml.utils;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.io.Writer;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Every line written to this writer will be enqueued on flush with a fixed capacity.
 * <p>Those lines can be awaited and consumed.</p>
 * <p>This is an asynchronous blocking implementation. Different threads can write and read on this writer.</p>
 */
public class DumperBus extends Writer {

    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    private final Dumper source;
    private final int capacity;
    private final StringBuilder lineBuffer = new StringBuilder();
    private volatile Thread producer;

    // Guard both the buffered lines and completion with the same monitor. Finishing
    // must never need a free queue slot, even when the producer was interrupted.
    private final Deque<String> lines = new ArrayDeque<>();
    private boolean closed;
    private Throwable error;

    public DumperBus(final Dumper source, int capacity) {
        Validate.notNull(source, "Source not provided");
        this.source = source;
        if (capacity <= 0) {
            throw new IllegalArgumentException("Capacity must be positive");
        }
        this.capacity = capacity;
    }

    public DumperBus(final Dumper source) {
        this(source, 100);
    }

    /**
     * Dump source values into this writer in a background thread.
     * @throws IOException if I/O error occurs
     */
    public void dump() throws IOException {
        this.runThread(() -> {
            this.producer = Thread.currentThread();
            try {
                this.source.dump(this);
                this.close();
            } catch (Throwable e) {
                this.finish(e);
            } finally {
                this.producer = null;
                this.executor.shutdown();
            }
        });
    }

    /**
     * Append to line a portion of an array of characters.
     * <p>Every line break ends a line, which is added to the queue, also if it is empty.</p>
     *
     * @param  str      Array of characters
     * @param  offset   Offset from which to start writing characters
     * @param  len      Number of characters to write
     *
     * @throws IndexOutOfBoundsException
     *         if {@code offset < 0} or {@code len < 0}
     *         or {@code offset+len > str.length}
     * @throws IOException if I/O error occurs
     */
    @Override
    @SuppressWarnings("SynchronizeOnNonFinalField")
    public void write(char[] str, int offset, int len) throws IOException {
        synchronized (lock) {
            final int end = offset + len;
            int start = offset;
            for (int i = offset; i < end; i++) {
                if (str[i] == '\n') {
                    this.lineBuffer.append(str, start, i - start);
                    this.newLine();
                    start = i + 1;
                }
            }
            if (start < end) {
                this.lineBuffer.append(str, start, end - start);
            }
        }
    }

    /**
     * Append the current characters to the queue as a new line, also if it is empty (a blank line),
     * and reset the current line buffer.
     * @throws IOException if I/O error occurs
     */
    private void newLine() throws IOException {
        final int length = this.lineBuffer.length();
        if (length > 0 && this.lineBuffer.charAt(length - 1) == '\r') {
            this.lineBuffer.setLength(length - 1); // \r\n line break
        }
        this.append(this.lineBuffer.toString());
        this.lineBuffer.setLength(0);
    }

    /**
     * Append the current characters to the queue as a new line, if any, and reset the current line buffer.
     * @throws IOException if I/O error occurs
     */
    @Override
    public synchronized void flush() throws IOException {
        if (this.lineBuffer.length() > 0) {
            this.append(this.lineBuffer.toString());
        }
        this.lineBuffer.setLength(0);
    }

    /**
     * Add a line to the queue.
     * @param line a new line to add
     * @throws IOException if I/O error occurs
     */
    private void append(final String line) throws IOException {
        synchronized (this.lines) {
            while (!this.closed && this.lines.size() == this.capacity) {
                this.waitForChange();
            }
            if (this.closed) {
                throw new IOException("Dumper bus is closed");
            }
            if (Thread.currentThread().isInterrupted()) {
                throw new InterruptedIOException("Interrupted while writing a line");
            }
            this.lines.addLast(line);
            this.lines.notifyAll();
        }
    }

    private void waitForChange() throws InterruptedIOException {
        try {
            this.lines.wait();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new InterruptedIOException("Interrupted while waiting for the dumper bus");
        }
    }

    /**
     * Wait for a line, draining queued lines before reporting completion or a source failure.
     * @return the next line, or null at the end of the file
     * @throws IOException if the source failed or the consumer was interrupted
     */
    public String await() throws IOException {
        try {
            synchronized (this.lines) {
                if (Thread.currentThread().isInterrupted()) {
                    throw new InterruptedIOException("Interrupted while awaiting the next line");
                }
                while (this.lines.isEmpty() && !this.closed) {
                    this.waitForChange();
                }
                if (!this.lines.isEmpty()) {
                    this.lines.notifyAll();
                    return this.lines.removeFirst();
                }
                if (this.error != null) {
                    final Throwable cause = this.error;
                    this.error = null;
                    throw new IOException("The source failed while dumping", cause);
                }
                return null;
            }
        } catch (InterruptedIOException e) {
            this.close();
            throw e;
        }
    }

    private void finish(final Throwable failure) {
        synchronized (this.lines) {
            if (!this.closed) {
                this.error = failure;
                this.closed = true;
                this.lines.notifyAll();
            }
        }
    }

    /**
     * Flush the last line when closed by the source. Closing from the consumer
     * cancels an unfinished dump, including a producer waiting for queue space.
     * @throws IOException if flushing fails
     */
    @Override
    public void close() throws IOException {
        if (this.isClosed()) {
            return;
        }
        if (Thread.currentThread() == this.producer) {
            if (Thread.currentThread().isInterrupted()) {
                throw new InterruptedIOException("Interrupted while dumping");
            }
            this.flush();
            this.finish(null);
        } else {
            this.finish(null);
            this.executor.shutdownNow();
        }
    }

    protected boolean isClosed() {
        synchronized (this.lines) {
            return this.closed;
        }
    }

    /**
     * Get the dumper source where values are read.
     * @return the dumper source
     */
    public Dumper source() {
        return this.source;
    }

    /**
     * Start a new thread executing a task.
     * @param task the task to run
     * @throws IOException if I/O error occurs
     */
    protected void runThread(final Task task) throws IOException {
        try {
            this.executor.submit(() -> {
                task.run();
                return null;
            });
        } catch (Exception e) {
            throw new IOException(e);
        }
    }

    /**
     * Source for dumping values to this writer.
     */
    @FunctionalInterface
    public interface Dumper {
        void dump(final Writer writer) throws IOException;
    }

    /**
     * A runnable task that may throw an exception.
     */
    @FunctionalInterface
    private interface Task {
        void run() throws Exception;
    }
}
