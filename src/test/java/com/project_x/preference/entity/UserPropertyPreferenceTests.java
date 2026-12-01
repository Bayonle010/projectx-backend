package com.project_x.preference.entity;

import com.project_x.user.entity.User;
import com.project_x.user.enums.PreferenceOnboardingStatus;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UserPropertyPreferenceTests {

    @Test
    void newAndBuiltUsersDefaultPreferenceOnboardingToPending() {
        assertEquals(
                PreferenceOnboardingStatus.PENDING,
                new User().getPreferenceOnboardingStatus()
        );
        assertEquals(
                PreferenceOnboardingStatus.PENDING,
                User.builder().build().getPreferenceOnboardingStatus()
        );
    }

    @Test
    void preferenceCollectionsDefaultToEmptyMutableSets() {
        UserPropertyPreference preference = UserPropertyPreference.builder()
                .build();

        assertNotNull(preference.getPropertyTypes());
        assertNotNull(preference.getAmenities());
        assertTrue(preference.getPropertyTypes().isEmpty());
        assertTrue(preference.getAmenities().isEmpty());
    }
}
