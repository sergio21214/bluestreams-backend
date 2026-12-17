package com.spmf.iptv.account;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class IptvAccountStoreTest {

    @Test
    void hashesValuesWithSha256() {
        assertEquals(
                "2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824",
                IptvAccountStore.sha256("hello")
        );
    }
}
