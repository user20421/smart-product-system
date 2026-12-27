package com.smart.common.test;

import org.junit.jupiter.api.extension.AfterAllCallback;
import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

public final class TestResourceExtension implements BeforeAllCallback, AfterAllCallback {

    @Override
    public void beforeAll(ExtensionContext context) {
        TestResources.activate(new TestResourceLease());
    }

    @Override
    public void afterAll(ExtensionContext context) throws Exception {
        TestResources.deactivate();
    }
}
