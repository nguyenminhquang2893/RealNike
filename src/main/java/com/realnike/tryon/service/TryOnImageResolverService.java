
package com.realnike.tryon.service;

import com.realnike.product.entity.ProductImage;
import com.realnike.product.entity.ProductVariant;
import com.realnike.tryon.repository.TryOnProductVariantRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Comparator;
import java.util.Locale;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class TryOnImageResolverService {

    private final TryOnProductVariantRepository productVariantRepository;

    @Value("${app.base-url:http://localhost:8080}")
    private String appBaseUrl;
    @Value("${upload.path:uploads}")
    private String uploadPath;

    public String resolveGarmentImageUrl(
            Long productId,
            ProductVariant variant) {

        if (variant == null || variant.getId() == null) {
            throw new IllegalArgumentException(
                    "Vui lòng chọn màu và kích cỡ");
        }

        if (variant.getProduct() == null
                || !Objects.equals(
                variant.getProduct().getId(), productId)) {
            throw new IllegalArgumentException(
                    "Biến thể không thuộc sản phẩm hiện tại");
        }

        if (!"ACTIVE".equalsIgnoreCase(variant.getStatus())) {
            throw new IllegalArgumentException(
                    "Biến thể không hoạt động");
        }

        if (variant.getColor() == null) {
            throw new IllegalArgumentException(
                    "Biến thể chưa có màu sắc");
        }

        String colorName = variant.getColor().getColorName();

        // Tìm ảnh từ tất cả biến thể cùng sản phẩm và màu.
        ProductImage selected = productVariantRepository
                .findAllByProductId(productId)
                .stream()
                .filter(v -> v.getColor() != null)
                .filter(v -> Objects.equals(
                        v.getColor().getId(),
                        variant.getColor().getId()))
                .filter(v -> v.getImages() != null)
                .flatMap(v -> v.getImages().stream())
                .filter(img -> StringUtils.hasText(
                        img.getImageUrl()))
                .filter(img -> matchesColor(
                        img.getImageUrl(), colorName))
                .filter(img -> resolveLocalPath(
                        img.getImageUrl()) != null)
                .sorted(Comparator
                        .comparing((ProductImage img) ->
                                !"TRY_ON".equalsIgnoreCase(img.getImageType()))
                        .thenComparing(img -> !isLaydownImage(img))
                        .thenComparing(img ->
                                !Boolean.TRUE.equals(
                                        img.getIsPrimary()))
                        .thenComparing(img ->
                                img.getSortOrder() == null
                                        ? Integer.MAX_VALUE
                                        : img.getSortOrder()))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "Không tìm thấy ảnh hợp lệ cho màu "
                                + colorName));

        Path imagePath = resolveLocalPath(
                selected.getImageUrl());

        if (imagePath == null) {
            throw new IllegalArgumentException(
                    "Không tìm thấy tệp ảnh sản phẩm");
        }

        return imagePath.toString();
    }

    private boolean isLaydownImage(ProductImage image) {
        return image.getImageUrl()
                .toLowerCase(Locale.ROOT)
                .contains("laydown");
    }

    private boolean matchesColor(
            String imageUrl, String colorName) {

        if (colorName == null) {
            return false;
        }

        String fileName = imageUrl
                .replace("\\", "/")
                .toLowerCase(Locale.ROOT);

        fileName = fileName.substring(
                fileName.lastIndexOf('/') + 1);

        String color = colorName
                .trim()
                .toLowerCase(Locale.ROOT);

        boolean black = fileName.contains("_djen_")
                || fileName.contains("_den_")
                || fileName.contains("_black_");

        boolean white = fileName.contains("_trang_")
                || fileName.contains("_white_");

        boolean pink = fileName.contains("_hong_")
                || fileName.contains("_pink_");

        // Nếu tên ảnh không chứa dấu hiệu màu đã biết,
        // sử dụng quan hệ màu trong database.
        if (!black && !white && !pink) {
            return true;
        }

        return switch (color) {
            case "đen" -> black;
            case "trắng" -> white;
            case "hồng" -> pink;
            default -> false;
        };
    }

    private Path resolveLocalPath(String imageUrl) {

        if (!StringUtils.hasText(imageUrl)) {
            return null;
        }

        String relativePath = imageUrl
                .replace("\\", "/")
                .replaceFirst("^/+", "");

        Path projectRoot = Paths.get(
                        System.getProperty("user.dir"))
                .toAbsolutePath()
                .normalize();

        Path uploadRoot = Paths.get(uploadPath).toAbsolutePath().normalize();
        String uploaded = relativePath.startsWith("uploads/") ? relativePath.substring(8) : relativePath;
        Path candidateUpload = uploadRoot.resolve(uploaded).normalize();
        if (candidateUpload.startsWith(uploadRoot) && Files.isRegularFile(candidateUpload)) return candidateUpload;
        Path[] roots = {
                projectRoot.resolve(
                        "src/main/resources/static"),
                projectRoot.resolve(
                        "target/classes/static")
        };

        for (Path root : roots) {

            Path candidate = root
                    .resolve(relativePath)
                    .normalize();

            if (candidate.startsWith(root)
                    && Files.isRegularFile(candidate)) {
                return candidate;
            }
        }

        return null;
    }

    public String toPublicUrl(String imageUrl) {

        if (!StringUtils.hasText(imageUrl)) {
            return imageUrl;
        }

        if (imageUrl.startsWith("http://")
                || imageUrl.startsWith("https://")
                || imageUrl.startsWith("/")) {
            return imageUrl;
        }

        String base = appBaseUrl.endsWith("/")
                ? appBaseUrl.substring(
                0, appBaseUrl.length() - 1)
                : appBaseUrl;

        return base + "/uploads/" + imageUrl;
    }
}
