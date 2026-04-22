package com.dhiraj.blockchain_voting.dto.response;

import com.dhiraj.blockchain_voting.enums.Role;
import lombok.Builder;
import lombok.Data;

import java.util.UUID;

@Data
@Builder
public class LoginResponse {
    private String token;
    private String tokenType;
    private UUID   voterId;
    private String email;
    private String fullName;
    private Role   role;
}