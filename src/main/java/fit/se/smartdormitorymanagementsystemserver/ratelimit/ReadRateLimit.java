package fit.se.smartdormitorymanagementsystemserver.ratelimit;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Explicitly opts a read endpoint into the shared Redis sliding window. Aliases share its key. */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface ReadRateLimit {
    String key();
    int maxRequests() default 5;
    int windowSeconds() default 2;
}
