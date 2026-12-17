package com.spmf.iptv.account;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IptvLivenessServiceTest {

    private final IptvLivenessService service =
            new IptvLivenessService();

    private IptvSafeHttp.FetchResult result(
            String contentType,
            String body
    ) {
        return new IptvSafeHttp.FetchResult(
                200,
                contentType,
                body.getBytes(StandardCharsets.UTF_8),
                10,
                null
        );
    }

    @Test
    void acceptsM3uPlaylist() {
        assertTrue(
                service.contentLooksValid(
                        result(
                                "audio/x-mpegurl",
                                "#EXTM3U\n#EXTINF:-1,Test\nhttp://example.com/1"
                        ),
                        "M3U"
                )
        );
    }

    @Test
    void rejectsHtmlLoginPage() {
        assertFalse(
                service.contentLooksValid(
                        result(
                                "text/html",
                                "<html><body>Invalid username</body></html>"
                        ),
                        "XTREAM"
                )
        );
    }

    @Test
    void acceptsXmltv() {
        assertTrue(
                service.contentLooksValid(
                        result(
                                "application/xml",
                                "<?xml version=\"1.0\"?><tv></tv>"
                        ),
                        "XMLTV"
                )
        );
    }

    @Test
    void acceptsTransportStreamSignature() {
        byte[] bytes = new byte[188];
        bytes[0] = 0x47;

        IptvSafeHttp.FetchResult result =
                new IptvSafeHttp.FetchResult(
                        200,
                        "video/mp2t",
                        bytes,
                        5,
                        null
                );

        assertTrue(service.contentLooksValid(result, "TS"));
    }

    @Test
    void rejectsXtreamPlainText() {
        assertFalse(
                service.contentLooksValid(
                        result("text/plain", "not a playlist"),
                        "XTREAM"
                )
        );
    }

    @Test
    void acceptsXtreamMpegurlContentType() {
        assertTrue(
                service.contentLooksValid(
                        result(
                                "application/vnd.apple.mpegurl",
                                "some content"
                        ),
                        "XTREAM"
                )
        );
    }
}
