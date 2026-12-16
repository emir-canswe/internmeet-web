package com.internmeet.web.listing;

import java.time.LocalDate;

public record ListingData(
        String title,
        String description,
        String city,
        int quota,
        LocalDate deadline) {
}
