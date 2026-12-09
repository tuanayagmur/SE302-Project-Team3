package edu.ieu.se302.examscheduler.storage;

/** A problem with the database file or with the data that should be saved. */
public class StorageException extends RuntimeException {

    public StorageException(String message) {
        super(message);
    }

    public StorageException(String message, Throwable cause) {
        super(message, cause);
    }
}
