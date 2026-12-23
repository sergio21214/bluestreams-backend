package com.spmf;

import com.spmf.dto.FavoriteDto;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Path("/favorites")
@Produces(MediaType.APPLICATION_JSON)
public class FavoriteResource {

    @GET
    public Response list(
            @HeaderParam("X-Profile-Id") Long profileId
    ) {
        if (profileId == null) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity("Missing X-Profile-Id")
                    .build();
        }

        List<UserFavorite> favorites = UserFavorite.list(
                "profileId = ?1 order by createdAt desc",
                profileId
        );

        List<FavoriteDto> result = new ArrayList<>();

        for (UserFavorite favorite : favorites) {
            MediaItem media = MediaItem.findById(favorite.mediaId);

            if (media != null) {
                result.add(toDto(media));
            }
        }

        return Response.ok(result).build();
    }

    @POST
    @Path("/{mediaId}")
    @Transactional
    public Response add(
            @PathParam("mediaId") Long mediaId,
            @HeaderParam("X-Profile-Id") Long profileId
    ) {
        if (profileId == null) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity("Missing X-Profile-Id")
                    .build();
        }

        MediaItem media = MediaItem.findById(mediaId);

        if (media == null) {
            return Response.status(Response.Status.NOT_FOUND).build();
        }

        UserFavorite favorite = UserFavorite.find(
                "profileId = ?1 and mediaId = ?2",
                profileId,
                mediaId
        ).firstResult();

        if (favorite == null) {
            favorite = new UserFavorite();
            favorite.profileId = profileId;
            favorite.mediaId = mediaId;
            favorite.createdAt = LocalDateTime.now();
            favorite.persist();
        }

        return Response.ok(toDto(media)).build();
    }

    @DELETE
    @Path("/{mediaId}")
    @Transactional
    public Response remove(
            @PathParam("mediaId") Long mediaId,
            @HeaderParam("X-Profile-Id") Long profileId
    ) {
        if (profileId == null) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity("Missing X-Profile-Id")
                    .build();
        }

        UserFavorite.delete(
                "profileId = ?1 and mediaId = ?2",
                profileId,
                mediaId
        );

        return Response.noContent().build();
    }

    private FavoriteDto toDto(MediaItem media) {
        return new FavoriteDto(
                media.id,
                media.title,
                media.poster,
                media.mediaType,
                media.genre,
                media.seriesTitle,
                media.seasonNumber,
                media.episodeNumber
        );
    }
}
