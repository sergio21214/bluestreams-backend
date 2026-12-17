package com.spmf.iptv.account;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IptvSafeHttpTest {

    @Test
    void normalizesContentTypes() {
        assertEquals("", IptvSafeHttp.normalizeContentType(null));
        assertEquals(
                "video/mp2t",
                IptvSafeHttp.normalizeContentType("Video/MP2T")
        );
    }

    @Test
    void comparesFetchResultsByArrayContent() {
        IptvSafeHttp.FetchResult first = new IptvSafeHttp.FetchResult(
                200,
                "text/plain",
                new byte[]{1, 2, 3},
                12L,
                null
        );
        IptvSafeHttp.FetchResult same = new IptvSafeHttp.FetchResult(
                200,
                "text/plain",
                new byte[]{1, 2, 3},
                12L,
                null
        );
        IptvSafeHttp.FetchResult differentPrefix = new IptvSafeHttp.FetchResult(
                200,
                "text/plain",
                new byte[]{9},
                12L,
                null
        );
        IptvSafeHttp.FetchResult differentStatus = new IptvSafeHttp.FetchResult(
                500,
                "text/plain",
                new byte[]{1, 2, 3},
                12L,
                null
        );

        assertEquals(first, first);
        assertEquals(first, same);
        assertEquals(first.hashCode(), same.hashCode());
        assertNotEquals(first, differentPrefix);
        assertNotEquals(first, differentStatus);
        assertNotEquals(first, "not a fetch result");
        assertNotEquals(first, null);
        assertTrue(first.toString().contains("prefix=[1, 2, 3]"));
        assertFalse(first.toString().isBlank());
    }
}
