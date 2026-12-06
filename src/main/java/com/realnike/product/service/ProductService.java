package com.realnike.product.service;

import com.realnike.product.dto.*;
import com.realnike.product.entity.*;
import com.realnike.product.mapper.ProductMapper;
import com.realnike.product.repository.*;
import com.realnike.promotion.Promotion;
import com.realnike.promotion.PromotionService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;import com.realnike.order.repository.OrderItemRepository;
import java.util.Map;
import java.util.HashMap;
import java.util.Comparator;

@Service
@RequiredArgsConstructor
@Transactional
public class ProductService {

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final ProductVariantRepository productVariantRepository;
    private final SizeRepository sizeRepository;
    private final ColorRepository colorRepository;
    private final PromotionService promotionService;
    private final OrderItemRepository orderItemRepository;


    @Transactional(readOnly = true)
    public Page<ProductResponse> getProductsPage(int page, int size) {
        Pageable pageable = PageRequest.of(
                page,
                size,
                Sort.by(Sort.Direction.DESC, "id")
        );

        return productRepository.findAll(pageable)
                .map(product -> {
                    ProductResponse res = ProductMapper.toProductResponse(product);
                    applyPromotionData(res, product);
                    return res;
                });
    }


    @Transactional(readOnly = true)
    public ProductResponse getProductDetail(Long productId) {
        // Sử dụng hàm findByIdWithVariants
        Product product = productRepository.findByIdWithVariants(productId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy sản phẩm với ID: " + productId));



        ProductResponse response = ProductMapper.toProductResponse(product);
        applyPromotionData(response, product);
        return response;
    }

    @Transactional(readOnly = true)
    public Page<ProductResponse> getActiveProductsPage(int page, int size) {
        Pageable pageable = PageRequest.of(
                page,
                size,
                Sort.by(Sort.Direction.DESC, "id")
        );

        return productRepository.findByStatus("ACTIVE", pageable)
                .map(product -> {
                    ProductResponse response = ProductMapper.toProductResponse(product);
                    applyPromotionData(response, product);
                    return response;
                });
    }



    @Transactional
    public Product saveProduct(ProductRequest request) {
        Product product;

        if (request.getId() != null) {
            product = productRepository.findById(request.getId())
                    .orElseThrow(() -> new RuntimeException("Không tìm thấy sản phẩm"));


            product.setStatus(request.getStatus());

        } else {
            product = new Product();


            product.setStatus("INACTIVE".equals(request.getStatus()) ? "INACTIVE" : "ACTIVE");
        }

        product.setName(request.getName());
        product.setDescription(request.getDescription());
        product.setBrand(request.getBrand());
        product.setMaterial(request.getMaterial() == null ? "" : request.getMaterial().trim().toLowerCase());
        product.setGender(request.getGender());

        if (request.getCategoryId() != null) {
            Category category = categoryRepository.findById(request.getCategoryId())
                    .orElseThrow(() -> new RuntimeException("Không tìm thấy danh mục"));
            product.setCategory(category);
        }

        return productRepository.save(product);
    }

    @Transactional
    public void saveProductWithVariants(ProductRequest request, org.springframework.web.multipart.MultipartHttpServletRequest form) {
        Product product = saveProduct(request);
        String[] colors = form.getParameterValues("newColorIds");
        String[] sizes = form.getParameterValues("newSizeIds");
        if (colors == null && sizes == null) {
            if (request.getId() == null) throw new IllegalArgumentException("Chọn màu và kích thước");
            return;
        }
        if (colors == null || sizes == null || colors.length * sizes.length > 100)
            throw new IllegalArgumentException("Chọn màu và kích thước hợp lệ (tối đa 100 biến thể)");
        for (String c : new java.util.LinkedHashSet<>(java.util.Arrays.asList(colors))) {
            Long color = Long.valueOf(c);
            var files = form.getFiles("images_" + c).stream().filter(f -> !f.isEmpty()).toArray(MultipartFile[]::new);
            Long first = null;
            for (String z : new java.util.LinkedHashSet<>(java.util.Arrays.asList(sizes))) {
                Long size = Long.valueOf(z);
                if (productVariantRepository.findByProductIdAndSizeIdAndColorId(product.getId(), size, color).isPresent()) continue;
                BigDecimal price = new BigDecimal(form.getParameter("price_" + c + "_" + z));
                int stock = Integer.parseInt(form.getParameter("stock_" + c + "_" + z));
                if (price.signum() <= 0 || stock < 0) throw new IllegalArgumentException("Giá hoặc tồn kho không hợp lệ");
                VariantRequest v = new VariantRequest();
                v.setProductId(product.getId()); v.setColorId(color); v.setSizeId(size); v.setPrice(price); v.setStockQuantity(stock);
                saveVariant(v);
                first = productVariantRepository.findByProductIdAndSizeIdAndColorId(product.getId(), size, color).orElseThrow().getId();
            }
            if (first == null) {
                first = productVariantRepository.findByProductIdAndColorId(product.getId(), color).stream().findFirst().orElseThrow().getId();
            }
            if (files.length > 0) uploadImages(first, files, true);
            var variants = productVariantRepository.findByProductIdAndColorId(product.getId(), color);
            if (request.getId() == null && files.length == 0) throw new IllegalArgumentException("Cần ảnh cho từng màu");
            for (var v : variants) {
                var images = productImageRepository.findByProductVariantIdOrderBySortOrderAsc(v.getId());
                if (images.isEmpty()) {
                    var source = variants.stream().flatMap(a -> productImageRepository.findByProductVariantIdOrderBySortOrderAsc(a.getId()).stream()).toList();
                    for (var img : source) {
                        ProductImage copy = new ProductImage(); copy.setProductVariant(v); copy.setImageUrl(img.getImageUrl()); copy.setIsPrimary(img.getIsPrimary()); copy.setImageType(img.getImageType()); copy.setSortOrder(img.getSortOrder()); productImageRepository.save(copy);
                    }
                }
            }
        }
    }

    @Transactional
    public void deleteProduct(Long id) {
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy sản phẩm"));

        product.setStatus("INACTIVE");


        if (product.getVariants() != null) {
            product.getVariants().forEach(v -> v.setStatus("INACTIVE"));
        }

        productRepository.save(product);
    }

    @Transactional
    public void saveVariant(VariantRequest request) {
        ProductVariant variant;
        if (request.getId() != null) {
            variant = productVariantRepository.findById(request.getId())
                    .orElseThrow(() -> new RuntimeException("Không tìm thấy biến thể"));
        } else {
            // Kiểm tra xem tổ hợp Size/Color này đã tồn tại cho sản phẩm này chưa
            Optional<ProductVariant> existing = productVariantRepository
                    .findByProductIdAndSizeIdAndColorId(request.getProductId(), request.getSizeId(), request.getColorId());

            if (existing.isPresent()) {
                throw new RuntimeException("Biến thể với Size và Màu này đã tồn tại!");
            }
            variant = new ProductVariant();
            variant.setProduct(productRepository.findById(request.getProductId()).orElseThrow());
            variant.setStatus("ACTIVE");
        }

        variant.setPrice(request.getPrice());
        variant.setStockQuantity(request.getStockQuantity());
        variant.setSize(sizeRepository.findById(request.getSizeId()).orElseThrow());
        variant.setColor(colorRepository.findById(request.getColorId()).orElseThrow());

        productVariantRepository.save(variant);
    }

    @Transactional
    public void deleteVariant(Long id) {
        ProductVariant variant = productVariantRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy biến thể"));

        variant.setStatus("INACTIVE");

        productVariantRepository.save(variant);
    }

    private final ProductImageRepository productImageRepository;
    @Value("${upload.path}")
    private String uploadPath;

    @Transactional
    public void uploadImages(Long variantId, MultipartFile[] files, boolean applyToSameColor) {
        ProductVariant currentVariant = productVariantRepository.findById(variantId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy biến thể"));

        List<ProductVariant> targetVariants = applyToSameColor && currentVariant.getColor() != null
                ? productVariantRepository.findByProductIdAndColorId(currentVariant.getProduct().getId(), currentVariant.getColor().getId())
                : List.of(currentVariant);

        try {
            // 1. Tạo thư mục uploads nếu chưa có
            String UPLOAD_DIR = this.uploadPath;
            java.nio.file.Path uploadPath = java.nio.file.Paths.get(UPLOAD_DIR);
            if (!java.nio.file.Files.exists(uploadPath)) {
                java.nio.file.Files.createDirectories(uploadPath);
            }

            for (int i = 0; i < files.length; i++) {
                // 2. Code lưu file vật lý thật sự
                if (files[i].isEmpty()) continue;
                if (files[i].getSize() > 5 * 1024 * 1024) throw new IllegalArgumentException("Ảnh tối đa 5 MB");
                var decoded = javax.imageio.ImageIO.read(files[i].getInputStream());
                if (decoded == null) throw new IllegalArgumentException("Chỉ hỗ trợ ảnh JPEG hoặc PNG hợp lệ");
                String fileName = java.util.UUID.randomUUID() + ".png";
                java.nio.file.Path filePath = uploadPath.resolve(fileName);
                javax.imageio.ImageIO.write(decoded, "PNG", filePath.toFile());

                // 3. Lưu data vào DB
                for (ProductVariant variant : targetVariants) {
                    ProductImage image = new ProductImage();
                    image.setProductVariant(variant);
                    image.setImageUrl(fileName); // Chỉ lưu tên file

                    // Chỉ set ảnh đầu tiên làm chính nếu chưa có ảnh nào
                    boolean hasNoImages = productImageRepository.countByProductVariantId(variant.getId()) == 0;
                    image.setIsPrimary(i == 0 && hasNoImages);
                    image.setImageType(i == 0 && hasNoImages ? "TRY_ON" : "GALLERY");

                    productImageRepository.save(image);
                }
            }
        } catch (Exception e) {
            throw new RuntimeException("Lỗi khi lưu file: " + e.getMessage());
        }
    }

    @Transactional(readOnly = true)
    public Page<ProductResponse> getProductsForPromotionPage(Promotion promo, int page, int size) {
        if (promo == null || promo.getCategories() == null || promo.getCategories().isEmpty()) {
            return Page.empty();
        }

        List<Long> catIds = promo.getCategories()
                .stream()
                .map(Category::getId)
                .toList();

        Pageable pageable = PageRequest.of(
                page,
                size,
                Sort.by(Sort.Direction.DESC, "id")
        );

        return productRepository.findByCategoryIdInAndStatus(catIds, "ACTIVE", pageable)
                .map(product -> {
                    ProductResponse res = ProductMapper.toProductResponse(product);
                    applyPromotionData(res, product);
                    return res;
                });
    }



    @Transactional
    public void setPrimaryImage(Long imageId, Long variantId) {
        // Reset tất cả ảnh của variant này về false
        List<ProductImage> images = productImageRepository.findByProductVariantIdOrderBySortOrderAsc(variantId);
        images.forEach(img -> img.setIsPrimary(false));
        productImageRepository.saveAll(images);

        // Set ảnh được chọn làm true
        ProductImage primary = productImageRepository.findById(imageId).orElseThrow();
        primary.setIsPrimary(true);
        productImageRepository.save(primary);
    }

    @Transactional
    public void deleteImage(Long imageId) {
        productImageRepository.deleteById(imageId);
    }

    /**
     * Lấy chi tiết biến thể dành riêng cho trang Quản lý hình ảnh
     */
    @Transactional(readOnly = true)
    public VariantDetailResponse getVariantDetail(Long variantId) {
        ProductVariant variant = productVariantRepository.findById(variantId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy biến thể"));

        // Map danh sách ảnh Entity sang ImageResponse DTO
        List<ImageResponse> images = variant.getImages().stream()
                .map(img -> ImageResponse.builder()
                        .id(img.getId())
                        .url(img.getImageUrl())
                        .isPrimary(img.getIsPrimary())
                        .build())
                .collect(Collectors.toList());

        return VariantDetailResponse.builder()
                .id(variant.getId())
                .productId(variant.getProduct().getId())
                .sizeName(variant.getSize().getSizeName())
                .colorName(variant.getColor().getColorName())
                .imageUrlsWithData(images)
                .build();
    }

    /**
     * Lấy tất cả sản phẩm đang bán (Status = ACTIVE)
     */
    @Transactional(readOnly = true)
    public List<ProductResponse> getAllActiveProducts() {
        List<Product> products = productRepository.findByStatus("ACTIVE");
        return products.stream()
                .map(p -> {
                    ProductResponse res = ProductMapper.toProductResponse(p);
                    applyPromotionData(res, p); // Nhồi thêm giá Khuyến mãi
                    return res;
                })
                .collect(Collectors.toList());
    }


    public List<Color> getAllColors() {
        return colorRepository.findAll();
    }

    public List<Size> getAllSizes() {
        return sizeRepository.findAll();
    }




    // Lấy danh sách thương hiệu không trùng lặp
    public List<String> getBrandsByCategory(Long categoryId) {
        return productRepository.findProductsByCategoryAndSub(categoryId).stream()
                .filter(p -> "ACTIVE".equalsIgnoreCase(p.getStatus()) && p.getBrand() != null && !p.getBrand().trim().isEmpty())
                .map(p -> p.getBrand().trim().toUpperCase()) // Chuẩn hóa in hoa
                .distinct()
                .collect(Collectors.toList());
    }

    // Lấy danh sách chất liệu không trùng lặp
    public List<String> getMaterialsByCategory(Long categoryId) {
        return productRepository.findProductsByCategoryAndSub(categoryId).stream()
                .filter(p -> "ACTIVE".equalsIgnoreCase(p.getStatus()) && p.getMaterial() != null && !p.getMaterial().trim().isEmpty())
                .map(p -> {
                    String m = p.getMaterial().trim();
                    return m.substring(0, 1).toUpperCase() + m.substring(1).toLowerCase(); // Chuẩn hóa chữ đầu
                })
                .distinct()
                .collect(Collectors.toList());
    }



    private void applyPromotionData(ProductResponse response, Product product) {
        BigDecimal originalPrice = product.getVariants().stream()
                .filter(v -> "ACTIVE".equalsIgnoreCase(v.getStatus()))
                .findFirst()
                .map(ProductVariant::getPrice)
                .orElse(BigDecimal.ZERO);

        Long promotionCategoryId = null;
        Promotion promo = null;

        if (product.getCategory() != null) {
            // 1. Thử danh mục trực tiếp của sản phẩm
            promotionCategoryId = product.getCategory().getId();
            promo = promotionService.getBestPromotionForCategory(promotionCategoryId);

            // 2. Nếu không có promotion ở danh mục con, thử danh mục cha
            if (promo == null && product.getCategory().getParent() != null) {
                promotionCategoryId = product.getCategory().getParent().getId();
                promo = promotionService.getBestPromotionForCategory(promotionCategoryId);
            }
        }

        // 3. Gắn thông tin promotion để badge sale lấy được
        if (promo != null) {
            response.setPromotionName(promo.getPromotionName());
            response.setDiscountType(promo.getDiscountType());
            response.setPromotionDiscountValue(promo.getDiscountValue());
        } else {
            response.setPromotionName(null);
            response.setDiscountType(null);
            response.setPromotionDiscountValue(null);
        }

        // 4. Tính giá giảm theo đúng category có promotion
        BigDecimal discountedPrice = promotionService.calculateDiscountedPrice(
                promotionCategoryId,
                originalPrice
        );

        response.setOriginalPrice(originalPrice);
        response.setDiscountedPrice(discountedPrice);
        response.setHasPromotion(discountedPrice.compareTo(originalPrice) < 0);

        // 5. Tính giá giảm cho từng biến thể
        if (response.getVariants() != null) {
            Long finalPromotionCategoryId = promotionCategoryId;

            response.getVariants().forEach(variant -> {
                BigDecimal vDiscounted = promotionService.calculateDiscountedPrice(
                        finalPromotionCategoryId,
                        variant.getPrice()
                );
                variant.setDiscountedPrice(vDiscounted);
            });
        }

        response.setIsNew(
                product.getCreatedAt() != null &&
                        product.getCreatedAt().isAfter(java.time.LocalDateTime.now().minusDays(7))
        );
    }

    public List<ProductResponse> getProductsForPromotion(Promotion promo) {
        if (promo == null || promo.getCategories().isEmpty()) return List.of();
        List<Long> catIds = promo.getCategories().stream().map(Category::getId).toList();
        return productRepository.findTop4ByCategoryIdInAndStatus(catIds, "ACTIVE")
                .stream().map(p -> {
                    ProductResponse res = ProductMapper.toProductResponse(p);
                    applyPromotionData(res, p);
                    return res;
                }).toList();
    }

    // search
    @Transactional(readOnly = true)
    public Page<ProductResponse> searchProductsPage(
            String keyword,
            List<Long> categoryIds,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            List<String> brands,
            List<String> materials,
            String sort,
            int page,
            int size
    ) {
        String kw = keyword == null ? "" : keyword.trim().toLowerCase();

        List<ProductResponse> filteredProducts = getAllActiveProducts()
                .stream()
                .filter(p -> kw.isBlank()
                        || p.getName().toLowerCase().contains(kw)
                        || (p.getBrand() != null && p.getBrand().toLowerCase().contains(kw))
                        || (p.getMaterial() != null && p.getMaterial().toLowerCase().contains(kw))
                )
                .filter(p -> categoryIds == null || categoryIds.isEmpty()
                        || categoryIds.contains(p.getCategoryId())
                )
                .filter(p -> brands == null || brands.isEmpty()
                        || brands.stream().anyMatch(b -> p.getBrand() != null && b.equalsIgnoreCase(p.getBrand()))
                )
                .filter(p -> materials == null || materials.isEmpty()
                        || materials.stream().anyMatch(m -> p.getMaterial() != null && m.equalsIgnoreCase(p.getMaterial()))
                )
                .filter(p -> minPrice == null || p.getDiscountedPrice().compareTo(minPrice) >= 0)
                .filter(p -> maxPrice == null || p.getDiscountedPrice().compareTo(maxPrice) <= 0)
                .collect(Collectors.toList());

        if ("priceAsc".equals(sort)) {
            filteredProducts.sort(Comparator.comparing(ProductResponse::getDiscountedPrice));
        } else if ("priceDesc".equals(sort)) {
            filteredProducts.sort(Comparator.comparing(ProductResponse::getDiscountedPrice).reversed());
        }

        int start = Math.min(page * size, filteredProducts.size());
        int end = Math.min(start + size, filteredProducts.size());

        Pageable pageable = PageRequest.of(page, size);
        return new PageImpl<>(filteredProducts.subList(start, end), pageable, filteredProducts.size());
    }

    @Transactional(readOnly = true)
    public List<String> getBrandsForSearch(String keyword) {
        String kw = keyword == null ? "" : keyword.trim().toLowerCase();

        return getAllActiveProducts().stream()
                .filter(p -> kw.isBlank() || p.getName().toLowerCase().contains(kw))
                .map(ProductResponse::getBrand)
                .filter(b -> b != null && !b.trim().isEmpty())
                .map(String::trim)
                .distinct()
                .toList();
    }

    @Transactional(readOnly = true)
    public List<String> getMaterialsForSearch(String keyword) {
        String kw = keyword == null ? "" : keyword.trim().toLowerCase();

        return getAllActiveProducts().stream()
                .filter(p -> kw.isBlank() || p.getName().toLowerCase().contains(kw))
                .map(ProductResponse::getMaterial)
                .filter(m -> m != null && !m.trim().isEmpty())
                .map(String::trim)
                .distinct()
                .toList();
    }

    @Transactional(readOnly = true)
    public Page<ProductResponse> getProductsByCategoryIdPage(
            Long rootId,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            List<String> brands,
            List<String> materials,
            List<String> sizes, List<String> colors, boolean inStock,
            String sort,
            int page,
            int size
    ) {
        List<ProductResponse> filteredProducts = getProductsByCategoryId(
                rootId,
                minPrice,
                maxPrice,
                brands,
                materials
        );

        filteredProducts.removeIf(p -> !matchesVariant(p, sizes, colors, inStock));
        if ("priceAsc".equals(sort)) {
            filteredProducts.sort(
                    Comparator.comparing(ProductResponse::getDiscountedPrice)
            );
        } else if ("priceDesc".equals(sort)) {
            filteredProducts.sort(
                    Comparator.comparing(ProductResponse::getDiscountedPrice).reversed()
            );
        } else if ("bestSeller".equals(sort)) {
            Map<Long, Long> soldMap = new HashMap<>();

            orderItemRepository.findBestSellerProductQuantity()
                    .forEach(row -> {
                        Long productId = ((Number) row[0]).longValue();
                        Long soldQuantity = ((Number) row[1]).longValue();
                        soldMap.put(productId, soldQuantity);
                    });

            filteredProducts.sort(
                    Comparator.comparing(
                            (ProductResponse p) -> soldMap.getOrDefault(p.getId(), 0L)
                    ).reversed()
            );
        }

        int start = Math.min(page * size, filteredProducts.size());
        int end = Math.min(start + size, filteredProducts.size());

        Pageable pageable = PageRequest.of(page, size);

        return new PageImpl<>(
                filteredProducts.subList(start, end),
                pageable,
                filteredProducts.size()
        );
    }

    @Transactional(readOnly = true)
    public List<ProductResponse> getProductsByCategoryId(
            Long categoryId,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            List<String> brands,
            List<String> materials
    ) {
        if (categoryId == null) {
            return List.of();
        }

        List<Product> products = productRepository.findProductsByCategoryAndSub(categoryId);

        return products.stream()
                .filter(p -> "ACTIVE".equalsIgnoreCase(p.getStatus()))

                .filter(p ->
                        brands == null ||
                                brands.isEmpty() ||
                                brands.stream().anyMatch(b ->
                                        p.getBrand() != null &&
                                                b.equalsIgnoreCase(p.getBrand())
                                )
                )

                .filter(p ->
                        materials == null ||
                                materials.isEmpty() ||
                                materials.stream().anyMatch(m ->
                                        p.getMaterial() != null &&
                                                m.equalsIgnoreCase(p.getMaterial())
                                )
                )

                .map(p -> {
                    ProductResponse res = ProductMapper.toProductResponse(p);
                    applyPromotionData(res, p);
                    return res;
                })

                .filter(res -> minPrice == null || res.getDiscountedPrice().compareTo(minPrice) >= 0)
                .filter(res -> maxPrice == null || res.getDiscountedPrice().compareTo(maxPrice) <= 0)

                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public Page<ProductResponse> searchProductsPage(
            String keyword,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            List<String> brands,
            List<String> materials,
            List<String> sizes, List<String> colors, boolean inStock,
            String sort,
            int page,
            int size
    ) {
        String kw = keyword == null ? "" : keyword.trim().toLowerCase();

        List<ProductResponse> filteredProducts = getAllActiveProducts()
                .stream()
                .filter(p -> kw.isBlank()
                        || p.getName().toLowerCase().contains(kw)
                        || (p.getBrand() != null && p.getBrand().toLowerCase().contains(kw))
                        || (p.getMaterial() != null && p.getMaterial().toLowerCase().contains(kw))
                )
                .filter(p -> brands == null || brands.isEmpty()
                                || brands.stream().anyMatch(b ->
                                p.getBrand() != null &&
                                        b.equalsIgnoreCase(p.getBrand())
                        )
                )
                .filter(p -> materials == null || materials.isEmpty()
                                || materials.stream().anyMatch(m ->
                                p.getMaterial() != null &&
                                        m.equalsIgnoreCase(p.getMaterial())
                        )
                )
                .filter(p -> minPrice == null || p.getDiscountedPrice().compareTo(minPrice) >= 0)
                .filter(p -> maxPrice == null || p.getDiscountedPrice().compareTo(maxPrice) <= 0)
                .collect(Collectors.toList());

        filteredProducts.removeIf(p -> !matchesVariant(p, sizes, colors, inStock));
        if ("priceAsc".equals(sort)) {
            filteredProducts.sort(
                    Comparator.comparing(ProductResponse::getDiscountedPrice)
            );
        } else if ("priceDesc".equals(sort)) {
            filteredProducts.sort(
                    Comparator.comparing(ProductResponse::getDiscountedPrice).reversed()
            );
        }

        int start = Math.min(page * size, filteredProducts.size());
        int end = Math.min(start + size, filteredProducts.size());

        Pageable pageable = PageRequest.of(page, size);

        return new PageImpl<>(
                filteredProducts.subList(start, end),
                pageable,
                filteredProducts.size()
        );
    }





    private boolean matchesVariant(ProductResponse p, List<String> sizes, List<String> colors, boolean inStock) {
        if ((sizes==null||sizes.isEmpty()) && (colors==null||colors.isEmpty()) && !inStock) return true;
        return p.getVariants()!=null && p.getVariants().stream().anyMatch(v ->
            (sizes==null||sizes.isEmpty()||sizes.contains(v.getSizeName())) &&
            (colors==null||colors.isEmpty()||colors.contains(v.getColorName())) &&
            (!inStock || (v.getStockQuantity()!=null && v.getStockQuantity()>0)));
    }
}
