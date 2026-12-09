package com.example.bookstore.service;

import com.example.bookstore.entity.Address;
import com.example.bookstore.entity.User;
import com.example.bookstore.repository.AddressRepository;
import com.example.bookstore.repository.OrderRepository;
import com.example.bookstore.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AddressServiceTest {

    @Mock
    private AddressRepository addressRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private OrderRepository orderRepository;

    @InjectMocks
    private AddressService addressService;

    @Test
    void deleteAddressSoftDeletesWhenReferencedByOrder() {
        Address address = Address.builder()
                .addressId(10L)
                .user(User.builder().userId(1L).build())
                .isDefault(true)
                .status("ACTIVE")
                .build();

        when(addressRepository.findByAddressIdAndUserUserId(10L, 1L)).thenReturn(Optional.of(address));
        when(orderRepository.existsByAddressId(10L)).thenReturn(true);

        addressService.deleteAddress(1L, 10L);

        assertEquals("DELETED", address.getStatus());
        assertFalse(address.getIsDefault());
        verify(addressRepository).save(address);
        verify(addressRepository, never()).delete(address);
    }

    @Test
    void deleteAddressHardDeletesWhenUnused() {
        Address address = Address.builder()
                .addressId(11L)
                .user(User.builder().userId(1L).build())
                .isDefault(false)
                .status("ACTIVE")
                .build();

        when(addressRepository.findByAddressIdAndUserUserId(11L, 1L)).thenReturn(Optional.of(address));
        when(orderRepository.existsByAddressId(11L)).thenReturn(false);

        addressService.deleteAddress(1L, 11L);

        verify(addressRepository).delete(address);
    }
}
