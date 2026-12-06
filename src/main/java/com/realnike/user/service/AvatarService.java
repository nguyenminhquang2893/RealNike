package com.realnike.user.service;

import com.realnike.user.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.*;
import java.util.UUID;

@Service
public class AvatarService {
    public static final String DEFAULT = "/images/default-avatar.svg";
    private final UserRepository users;
    private final Path directory;
    public AvatarService(UserRepository users, @Value("${upload.path}") String uploadPath) {
        this.users = users;
        this.directory = Paths.get(uploadPath).toAbsolutePath().normalize().resolve("avatars");
    }
    public static String display(String url) {
        return url == null || url.isBlank() ? DEFAULT : url;
    }
    @Transactional
    public void update(String email, MultipartFile file) {
        var user = users.findByEmail(email).orElseThrow(() -> new IllegalArgumentException("Không tìm thấy tài khoản."));
        user.setAvatarUrl(store(file));
        users.save(user);
    }
    @Transactional
    public void reset(String email) {
        var user = users.findByEmail(email).orElseThrow(() -> new IllegalArgumentException("Không tìm thấy tài khoản."));
        user.setAvatarUrl(null);
        users.save(user);
    }
    public String store(MultipartFile file) {
        if (file == null || file.isEmpty() || file.getSize() > 2 * 1024 * 1024)
            throw new IllegalArgumentException("Chọn ảnh JPG hoặc PNG, tối đa 2 MB.");
        try (var input = file.getInputStream(); ImageInputStream stream = ImageIO.createImageInputStream(input)) {
            if (stream == null) throw new IllegalArgumentException("Ảnh không hợp lệ.");
            var readers = ImageIO.getImageReaders(stream);
            if (!readers.hasNext()) throw new IllegalArgumentException("Ảnh không hợp lệ.");
            ImageReader reader = readers.next();
            try {
                reader.setInput(stream, true, true);
                String format = reader.getFormatName();
                if (!format.equalsIgnoreCase("JPEG") && !format.equalsIgnoreCase("PNG"))
                    throw new IllegalArgumentException("Chỉ hỗ trợ JPG và PNG.");
                int w = reader.getWidth(0), h = reader.getHeight(0);
                if (w < 1 || h < 1 || w > 4096 || h > 4096)
                    throw new IllegalArgumentException("Kích thước ảnh tối đa 4096 × 4096 pixel.");
                BufferedImage image = reader.read(0);
                int side = Math.min(w, h), x = (w-side)/2, y = (h-side)/2;
                BufferedImage output = new BufferedImage(384, 384, BufferedImage.TYPE_INT_RGB);
                Graphics2D g = output.createGraphics();
                try {
                    g.setColor(Color.WHITE); g.fillRect(0,0,384,384);
                    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                    g.drawImage(image,0,0,384,384,x,y,x+side,y+side,null);
                } finally { g.dispose(); }
                Files.createDirectories(directory);
                String name = UUID.randomUUID() + ".jpg";
                Path target = directory.resolve(name);
                try (var out = Files.newOutputStream(target, StandardOpenOption.CREATE_NEW)) {
                    if (!ImageIO.write(output,"jpg",out)) throw new IOException("JPEG encoder unavailable");
                } catch (IOException ex) { Files.deleteIfExists(target); throw ex; }
                return "/uploads/avatars/" + name;
            } finally { reader.dispose(); }
        } catch (IOException ex) { throw new IllegalArgumentException("Không thể đọc hoặc lưu ảnh. Vui lòng thử lại.", ex); }
    }
}
