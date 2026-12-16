package com.internmeet.web.cv;

import java.util.List;

public record CvData(
        String fullName,
        String email,
        String phone,
        String university,
        String department,
        Integer graduationYear,
        List<String> skills,
        String about) {
}
