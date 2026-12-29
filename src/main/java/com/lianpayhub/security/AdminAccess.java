package com.lianpayhub.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Explicit per-handler policy. Every listed permission is required. */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface AdminAccess {
    enum Scope { PERMISSIONS, LOGIN, SELF, SUPER_ADMIN }

    String[] value() default {};
    Scope scope() default Scope.PERMISSIONS;

    /** Creating or reactivating website credentials requires all website privileges. */
    boolean fullWebsite() default false;
}
