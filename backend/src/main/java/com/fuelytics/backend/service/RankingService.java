package com.fuelytics.backend.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.fuelytics.backend.dto.RankingProjection;
import com.fuelytics.backend.repository.VehicleRepository;
import com.fuelytics.backend.repository.UserRepository;
import com.fuelytics.backend.entity.User;

@Service
public class RankingService {

    private final VehicleRepository vehicleRepository;
    private final UserRepository userRepository;

    public RankingService(VehicleRepository vehicleRepository, UserRepository userRepository) {
        this.vehicleRepository = vehicleRepository;
        this.userRepository = userRepository;
    }

    private org.springframework.data.domain.Pageable window(int page, int size) {
        if (page < 1 || size < 1 || size > 100 || (long) page * size > Integer.MAX_VALUE)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Página o tamaño no válido");
        return org.springframework.data.domain.PageRequest.of(page - 1, size);
    }

    public List<RankingProjection> getGlobalRanking(int page, int size) {
        return vehicleRepository.getGlobalRanking(window(page, size));
    }

    public List<RankingProjection> getFriendsRanking(String email, int page, int size) {
        User user = userRepository.findByEmail(email);
        if (user == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario no encontrado");
        }
        return vehicleRepository.getFriendsRanking(user.getId(), window(page, size));
    }
}
