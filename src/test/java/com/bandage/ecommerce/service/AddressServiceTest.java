package com.bandage.ecommerce.service;

import com.bandage.ecommerce.dto.request.AddressRequest;
import com.bandage.ecommerce.exception.ApiException;
import com.bandage.ecommerce.repository.AddressRepository;
import com.bandage.ecommerce.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.util.Optional;

import static com.bandage.ecommerce.support.TestFixtures.address;
import static com.bandage.ecommerce.support.TestFixtures.user;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AddressServiceTest {

    private static final long USER_ID = 1L;
    private static final long ADDRESS_ID = 10L;

    @Mock private AddressRepository addressRepository;
    @Mock private UserRepository userRepository;

    @InjectMocks private AddressService addressService;

    private static AddressRequest updateRequest(long id) {
        AddressRequest request = new AddressRequest();
        request.setId(id);
        request.setTitle("İş");
        request.setName("Ad");
        request.setSurname("Soyad");
        request.setPhone("05000000000");
        request.setCity("Ankara");
        request.setDistrict("Çankaya");
        request.setNeighborhood("Kızılay");
        return request;
    }

    private static HttpStatus statusOf(Throwable t) {
        return ((ApiException) t).getStatus();
    }

    @Test
    void updateOfAnotherUsersAddressReturns404() {
        when(addressRepository.findById(ADDRESS_ID)).thenReturn(Optional.of(address(ADDRESS_ID, user(2L))));

        assertThatThrownBy(() -> addressService.updateAddress(USER_ID, updateRequest(ADDRESS_ID)))
                .isInstanceOf(ApiException.class)
                .hasMessage("Adres bulunamadı veya size ait değil")
                .satisfies(e -> assertThat(statusOf(e)).isEqualTo(HttpStatus.NOT_FOUND));

        verify(addressRepository, never()).save(any());
    }

    @Test
    void updateCannotTellAnotherUsersAddressFromAMissingOne() {
        long missingAddressId = 11L;
        when(addressRepository.findById(ADDRESS_ID)).thenReturn(Optional.of(address(ADDRESS_ID, user(2L))));
        when(addressRepository.findById(missingAddressId)).thenReturn(Optional.empty());

        Throwable otherUsersAddress = catchThrowable(() -> addressService.updateAddress(USER_ID, updateRequest(ADDRESS_ID)));
        Throwable missingAddress = catchThrowable(() -> addressService.updateAddress(USER_ID, updateRequest(missingAddressId)));

        assertThat(otherUsersAddress).hasMessage(missingAddress.getMessage());
        assertThat(statusOf(otherUsersAddress)).isEqualTo(statusOf(missingAddress));
    }
}
