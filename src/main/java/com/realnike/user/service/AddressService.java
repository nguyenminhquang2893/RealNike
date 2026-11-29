package com.realnike.user.service;

import com.realnike.user.dto.AddressRequest;
import com.realnike.user.dto.AddressResponse;
import com.realnike.user.entity.Address;
import com.realnike.user.entity.User;
import com.realnike.user.repository.AddressRepository;
import com.realnike.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class AddressService {

    private final AddressRepository addressRepository;
    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public List<AddressResponse> getMyAddresses(String email) {
        User user = userRepository.findByEmail(email).orElseThrow();
        return addressRepository.findByUserIdOrderByIsDefaultDescIdDesc(user.getId())
                .stream().map(this::toResponse).collect(Collectors.toList());
    }

    @Transactional
    public void addAddress(String email, AddressRequest request) {
        User user = userRepository.findByEmail(email).orElseThrow();

        // Nếu đây là địa chỉ đầu tiên hoặc user chọn làm mặc định, reset các địa chỉ cũ
        List<Address> currentAddresses = addressRepository.findByUserIdOrderByIsDefaultDescIdDesc(user.getId());
        boolean isDefault = currentAddresses.isEmpty() || (request.getIsDefault() != null && request.getIsDefault());

        if (isDefault) {
            currentAddresses.forEach(a -> a.setIsDefault(false));
            addressRepository.saveAll(currentAddresses);
        }

        Address address = Address.builder()
                .user(user)
                .receiverName(request.getReceiverName())
                .phone(request.getPhone())
                .province(request.getProvince())
                .district(request.getDistrict())
                .ward(request.getWard())
                .addressDetail(request.getAddressDetail())
                .isDefault(isDefault)
                .build();
        addressRepository.save(address);
    }

    @Transactional
    public void deleteAddress(Long addressId, String email) {
        Address address = addressRepository.findById(addressId).orElseThrow();
        if (!address.getUser().getEmail().equals(email)) {
            throw new RuntimeException("Không có quyền xóa!");
        }
        addressRepository.delete(address);
    }

    private AddressResponse toResponse(Address address) {
        String fullAddress = String.format("%s, %s, %s, %s",
                address.getAddressDetail(),
                address.getWard(),
                address.getDistrict(),
                address.getProvince());

        return AddressResponse.builder()
                .id(address.getId())
                .receiverName(address.getReceiverName())
                .phone(address.getPhone())
                .province(address.getProvince())
                .district(address.getDistrict())
                .ward(address.getWard())
                .addressDetail(address.getAddressDetail())
                .fullAddress(fullAddress)
                .isDefault(address.getIsDefault())
                .build();
    }

    @Transactional
    public void updateAddress(Long addressId, String email, AddressRequest request) {
        Address address = addressRepository.findById(addressId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy địa chỉ"));

        if (!address.getUser().getEmail().equals(email)) {
            throw new RuntimeException("Không có quyền sửa địa chỉ này!");
        }

        if (request.getIsDefault() != null && request.getIsDefault()) {
            List<Address> addresses = addressRepository.findByUserIdOrderByIsDefaultDescIdDesc(address.getUser().getId());
            addresses.forEach(a -> a.setIsDefault(false));
            addressRepository.saveAll(addresses);
            address.setIsDefault(true);
        }

        address.setReceiverName(request.getReceiverName());
        address.setPhone(request.getPhone());
        address.setProvince(request.getProvince());
        address.setDistrict(request.getDistrict());
        address.setWard(request.getWard());
        address.setAddressDetail(request.getAddressDetail());

        addressRepository.save(address);
    }

    @Transactional
    public void setDefaultAddress(Long addressId, String email) {
        Address address = addressRepository.findById(addressId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy địa chỉ"));

        if (!address.getUser().getEmail().equals(email)) {
            throw new RuntimeException("Không có quyền cập nhật địa chỉ này!");
        }

        List<Address> addresses = addressRepository.findByUserIdOrderByIsDefaultDescIdDesc(address.getUser().getId());

        addresses.forEach(a -> a.setIsDefault(false));
        address.setIsDefault(true);

        addressRepository.saveAll(addresses);
    }
}