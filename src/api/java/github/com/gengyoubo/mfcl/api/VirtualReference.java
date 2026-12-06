package github.com.gengyoubo.mfcl.api;

import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.function.Supplier;

/** A lazy, typed reference to a host value supplied by a compatibility library. */
@FunctionalInterface
public interface VirtualReference<T> extends Supplier<T> {
    /** Resolve the current value, returning empty when the backing registry or value is unavailable. */
    Optional<T> find();

    /** Resolve a required value, throwing {@link NoSuchElementException} if it is unavailable. */
    @Override
    default T get() {
        return find().orElseThrow();
    }
}
