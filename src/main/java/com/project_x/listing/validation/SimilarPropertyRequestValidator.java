package com.project_x.listing.validation;

import com.project_x.adress.repository.LgaRepository;
import com.project_x.adress.repository.StateRepository;
import com.project_x.core.exception.BadRequestException;
import com.project_x.listing.dto.request.SimilarPropertyRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Protects location ranking from incomplete coordinates, invalid ranges and
 * inconsistent state/LGA combinations.
 */
@Component
@RequiredArgsConstructor
public class SimilarPropertyRequestValidator {

    private final StateRepository stateRepository;
    private final LgaRepository lgaRepository;

    /** Validates only the optional location context used for ranking. */
    public void validate(SimilarPropertyRequest request) {
        boolean hasLatitude = request.getNearLatitude() != null;
        boolean hasLongitude = request.getNearLongitude() != null;

        if (hasLatitude != hasLongitude) {
            throw new BadRequestException(
                    "Both nearLatitude and nearLongitude must be provided together"
            );
        }
        if (hasLatitude && (request.getNearLatitude() < -90
                || request.getNearLatitude() > 90)) {
            throw new BadRequestException(
                    "nearLatitude must be between -90 and 90"
            );
        }
        if (hasLongitude && (request.getNearLongitude() < -180
                || request.getNearLongitude() > 180)) {
            throw new BadRequestException(
                    "nearLongitude must be between -180 and 180"
            );
        }
        if (request.getNearLgaId() != null
                && request.getNearStateId() == null) {
            throw new BadRequestException(
                    "nearStateId is required when nearLgaId is provided"
            );
        }
        if (request.getNearStateId() != null
                && !stateRepository.existsById(request.getNearStateId())) {
            throw new BadRequestException("The nearby state does not exist");
        }
        if (request.getNearLgaId() != null
                && !lgaRepository.existsByIdAndState_Id(
                        request.getNearLgaId(),
                        request.getNearStateId()
                )) {
            throw new BadRequestException(
                    "The nearby local government area does not belong to the nearby state"
            );
        }
    }
}
