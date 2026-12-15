package com.spmf;

import io.quarkus.hibernate.orm.panache.Panache;
import jakarta.annotation.security.RolesAllowed;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.List;
import java.util.Locale;

@Path("/admin/music/media")
@RolesAllowed("ADMIN")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class MusicMediaAdminResource {

    public record MusicMediaItem(
            Long id,
            String title,
            String artist,
            String album,
            String genre,
            String filename,
            Integer trackNumber,
            Long durationMs,
            String poster
    ) {
    }

    public record MusicMediaUpdateRequest(
            List<Long> ids,
            String genre,
            String artist,
            Integer trackNumber
    ) {
    }

    public record MusicMediaPage(
            List<MusicMediaItem> items,
            long total,
            int limit,
            int offset
    ) {
    }

    public record MusicMediaUpdateResponse(
            int updated
    ) {
    }

    @GET
    @Transactional
    public MusicMediaPage list(
            @QueryParam("limit") @DefaultValue("150") int limit,
            @QueryParam("offset") @DefaultValue("0") int offset,
            @QueryParam("search") String search,
            @QueryParam("missingGenre")
            @DefaultValue("false") boolean missingGenre
    ) {

        int safeLimit =
                Math.min(Math.max(limit, 1), 500);

        int safeOffset =
                Math.max(offset, 0);

        String term =
                normalizeSearch(search);

        StringBuilder where =
                new StringBuilder(
                        " where m.mediaType = :type"
                );

        if (missingGenre) {
            where.append(
                    " and (m.genre is null or trim(m.genre) = '')"
            );
        }

        if (term != null) {
            where.append(
                    " and ("
                            + "lower(m.title) like :term"
                            + " or lower(m.artist) like :term"
                            + " or lower(m.album) like :term"
                            + " or lower(m.genre) like :term"
                            + " or lower(m.filename) like :term"
                            + ")"
            );
        }

        var countQuery =
                Panache.getEntityManager()
                        .createQuery(
                                "select count(m) from MediaItem m"
                                        + where,
                                Long.class
                        )
                        .setParameter("type", "music");

        var listQuery =
                Panache.getEntityManager()
                        .createQuery(
                                "select m from MediaItem m"
                                        + where
                                        + " order by m.id desc",
                                MediaItem.class
                        )
                        .setParameter("type", "music");

        if (term != null) {
            String like = "%" + term + "%";
            countQuery.setParameter("term", like);
            listQuery.setParameter("term", like);
        }

        long total =
                countQuery.getSingleResult();

        List<MusicMediaItem> items =
                listQuery
                        .setFirstResult(safeOffset)
                        .setMaxResults(safeLimit)
                        .getResultList()
                        .stream()
                        .map(item ->
                                new MusicMediaItem(
                                        item.id,
                                        item.title,
                                        item.artist,
                                        item.album,
                                        item.genre,
                                        item.filename,
                                        item.trackNumber,
                                        item.durationMs,
                                        item.poster
                                )
                        )
                        .toList();

        return new MusicMediaPage(
                items,
                total,
                safeLimit,
                safeOffset
        );
    }

    @PUT
    @Transactional
    public Response update(
            MusicMediaUpdateRequest request
    ) {

        if (
                request == null ||
                        request.ids() == null ||
                        request.ids().isEmpty()
        ) {
            throw new BadRequestException("ids is required");
        }

        if (request.ids().size() > 500) {
            throw new BadRequestException("too many ids");
        }

        String genre =
                normalize(request.genre());

        String artist =
                normalize(request.artist());

        Integer trackNumber =
                request.trackNumber();

        if (trackNumber != null && trackNumber < 1) {
            throw new BadRequestException(
                    "trackNumber must be >= 1"
            );
        }

        if (
                genre == null &&
                        artist == null &&
                        trackNumber == null
        ) {
            throw new BadRequestException(
                    "genre, artist or trackNumber is required"
            );
        }

        int updated = 0;

        for (Long id : request.ids()) {

            if (id == null) {
                continue;
            }

            MediaItem item =
                    MediaItem.findById(id);

            if (
                    item == null ||
                            !"music".equals(item.mediaType)
            ) {
                continue;
            }

            if (genre != null) {
                item.genre = genre;
            }

            if (artist != null) {
                item.artist = artist;
            }

            if (trackNumber != null) {
                item.trackNumber = trackNumber;
            }

            updated++;
        }

        return Response.ok(
                new MusicMediaUpdateResponse(updated)
        ).build();
    }

    private String normalizeSearch(String value) {

        if (value == null || value.isBlank()) {
            return null;
        }

        return value.trim().toLowerCase(Locale.ROOT);
    }

    private String normalize(String value) {

        if (value == null) {
            return null;
        }

        String trimmed =
                value.trim();

        return trimmed.isEmpty()
                ? null
                : trimmed;
    }
}
