package com.dhiraj.blockchain_voting.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.Getter;

@Data
@Getter
public class CreateAdminRequest {
	
	@NotBlank(message = "full name is required")
	private String fullName;
	
	@Email(message = "must be a valid email")
	@NotBlank(message = "email is required")
	private String email;
	
	@NotBlank(message = "password is required")
	@Size(min = 8, message = "password must be at least 8 characters long")
	private String password;
	

}
