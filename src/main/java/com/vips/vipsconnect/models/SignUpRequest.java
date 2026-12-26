package com.vips.vipsconnect.models;

/** What the app sends when someone creates an account. */
public record SignUpRequest(
        String name,
        String email,
        String password,
        String role,
        String course,
        Integer semester,
        String teacherCode
) {
}
