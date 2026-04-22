package com.dhiraj.blockchain_voting.security;

import com.dhiraj.blockchain_voting.entity.Voter;
import com.dhiraj.blockchain_voting.repository.VoterRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.*;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class VoterUserDetailsService implements UserDetailsService {

    private final VoterRepository voterRepository;

    @Override
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        Voter voter = voterRepository.findByEmail(email)
                .orElseThrow(() -> new UsernameNotFoundException("Voter not found: " + email));

        return new org.springframework.security.core.userdetails.User(
                voter.getEmail(),
                voter.getPasswordHash(),
                List.of(new SimpleGrantedAuthority("ROLE_" + voter.getRole().name()))
        );
    }
}