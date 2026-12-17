package com.spmf.iptv.config;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertSame;

class ResolverFactoryTest {

    private record TestProvider(Optional<String> user)
            implements IPTVConfig.Provider {

        @Override
        public String name() {
            return "test";
        }

        @Override
        public Optional<String> url() {
            return Optional.empty();
        }

        @Override
        public Optional<String> server() {
            return Optional.empty();
        }

        @Override
        public Optional<String> pass() {
            return Optional.empty();
        }

        @Override
        public Optional<String> type() {
            return Optional.empty();
        }
    }

    @Test
    void selectsResolverBasedOnConfiguredUser() {
        M3UResolver m3u = new M3UResolver();
        XtreamResolver xtream = new XtreamResolver();
        ResolverFactory factory = new ResolverFactory();
        factory.m3uResolver = m3u;
        factory.xtreamResolver = xtream;

        assertSame(
                m3u,
                factory.get(new TestProvider(Optional.empty()))
        );
        assertSame(
                xtream,
                factory.get(new TestProvider(Optional.of("user")))
        );
    }
}
