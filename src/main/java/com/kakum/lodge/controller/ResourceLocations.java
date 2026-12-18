package com.kakum.lodge.controller;

import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;

/**
 * The one way every controller builds a {@code Location} header: the resource's canonical path on the current host
 * and context path, whichever route created it. Behind a proxy, the forwarded headers set the host for all alike.
 */
final class ResourceLocations {

    private ResourceLocations() {}

    static URI booking(Long id) { return at("/api/bookings/{id}", id); }

    static URI cabin(Long id) { return at("/api/cabins/{id}", id); }

    private static URI at(String path, Long id) {
        return ServletUriComponentsBuilder.fromCurrentContextPath().path(path).buildAndExpand(id).toUri();
    }
}
