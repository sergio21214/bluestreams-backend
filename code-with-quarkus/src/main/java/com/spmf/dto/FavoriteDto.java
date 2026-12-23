package com.spmf.dto;

public record FavoriteDto(
        Long id,
        String title,
        String poster,
        String mediaType,
        String genre,
        String seriesTitle,
        Integer seasonNumber,
        Integer episodeNumber
) {
}
