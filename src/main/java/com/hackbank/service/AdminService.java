package com.hackbank.service;

import com.hackbank.domain.User;
import com.hackbank.dto.UserResponse;
import com.hackbank.exception.ApiException;
import com.hackbank.repository.UserRepository;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class AdminService {

    private final UserRepository userRepository;

    public AdminService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public List<UserResponse> listUsers() {
        Sort sort = Sort.by(Sort.Order.asc("createdAt"), Sort.Order.asc("id"));
        return userRepository.findAll(sort).stream()
                .map(UserResponse::from)
                .toList();
    }

    @Transactional
    public UserResponse setBlocked(UUID adminId, UUID userId, boolean blocked) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> ApiException.notFound("User not found"));
        if (blocked && user.getId().equals(adminId)) {
            throw ApiException.badRequest("Administrator cannot block themselves");
        }
        if (user.isBlocked() != blocked) {
            user.setBlocked(blocked);
            userRepository.save(user);
        }
        return UserResponse.from(user);
    }
}
