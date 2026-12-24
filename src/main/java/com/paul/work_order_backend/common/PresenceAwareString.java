package com.paul.work_order_backend.common;

import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.deser.jdk.StringDeserializer;

/**
 * String deserializers that let a request record tell an absent JSON key from an explicit null.
 * The rejected form is read as an empty string, which normal validation then refuses.
 */
public final class PresenceAwareString {

    private PresenceAwareString() {
    }

    /** Key is mandatory: absent becomes "", explicit null stays null. */
    public static class RequiredNullable extends StringDeserializer {
        @Override
        public Object getAbsentValue(DeserializationContext ctxt) {
            return "";
        }

        @Override
        public Object getNullValue(DeserializationContext ctxt) {
            return null;
        }
    }

    /** Key is optional but not nullable: absent stays null, explicit null becomes "". */
    public static class OptionalNonNull extends StringDeserializer {
        @Override
        public Object getAbsentValue(DeserializationContext ctxt) {
            return null;
        }

        @Override
        public Object getNullValue(DeserializationContext ctxt) {
            return "";
        }
    }
}
