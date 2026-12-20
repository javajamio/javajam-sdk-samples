package io.javajam.samples.authorizer;

import io.javajam.protocol.entity.work_report.WorkExecResultEnum;
import io.javajam.sdk.testkit.Authorization;
import io.javajam.sdk.testkit.LocalJam;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class NullAuthorizerTest {

    @Test
    public void authorizesTest() throws Exception {
        Authorization authorization = LocalJam.authorize(NullAuthorizer.class, 1);

        assertEquals(WorkExecResultEnum.OK, authorization.result());
        assertEquals(0, authorization.output().length());
    }
}
