package com.spmf.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class CreateUserRequest {

    @NotBlank
    @Size(min = 2, max = 100)
    public String username;

    @NotBlank
    @Size(min = 6, max = 200)
    public String password;

    public String role;

    @Email
    @Size(max = 255)
    public String email;
}
