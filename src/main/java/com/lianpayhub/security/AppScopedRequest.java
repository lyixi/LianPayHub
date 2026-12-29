package com.lianpayhub.security;

/** The application selected by the deserialized business request. */
public interface AppScopedRequest {
    String appId();
}
