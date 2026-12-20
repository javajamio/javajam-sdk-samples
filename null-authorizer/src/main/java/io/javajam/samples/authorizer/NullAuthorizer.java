package io.javajam.samples.authorizer;

import io.javajam.sdk.Authorizer;
import io.javajam.sdk.context.AuthorizeContext;
import io.javajam.sdk.util.Bytes;

// authorizes every work package on every core, with an empty trace
public final class NullAuthorizer implements Authorizer {

    @Override
    public Bytes isAuthorized(AuthorizeContext ctx) {
        return Bytes.wrap(new byte[0]);
    }
}
