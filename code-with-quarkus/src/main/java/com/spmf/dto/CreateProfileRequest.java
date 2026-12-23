package com.spmf.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class CreateProfileRequest {

    @NotBlank
    @Size(max = 100)
    public String profileName;

    public Boolean isKidsProfile;
}
