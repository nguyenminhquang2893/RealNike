package com.realnike.config;

import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.context.annotation.Configuration;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.TimeUnit;

@Configuration
public class PythonServerConfig {
    private static final Logger log = LoggerFactory.getLogger(PythonServerConfig.class);

    @Value("${tryon.python.auto-start:true}")
    private boolean autoStart;

    @Value("${tryon.python.executable:python}")
    private String executable;

    @Value("${tryon.python.script:ai-python/tryon_server.py}")
    private String script;

    @Value("${tryon.ai.url:http://127.0.0.1:5001}")
    private String aiUrl;

    private Process ownedProcess;
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(1)).build();

    private boolean healthy() {
        try {
            HttpRequest request = HttpRequest.newBuilder(
                            URI.create(aiUrl.replaceAll("/+$", "") + "/health"))
                    .timeout(Duration.ofSeconds(2)).GET().build();
            HttpResponse<String> response = http.send(request,
                    HttpResponse.BodyHandlers.ofString());
            return response.statusCode() == 200 && response.body().contains("running");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (Exception e) {
            return false;
        }
    }

    @EventListener(ApplicationReadyEvent.class)
    public synchronized void startPython() {
        if (!autoStart) return;
        try {
            URI uri = URI.create(aiUrl);
            if (!("127.0.0.1".equals(uri.getHost()) || "localhost".equalsIgnoreCase(uri.getHost()))
                    || uri.getPort() != 5001) {
                log.warn("Python auto-start skipped: Flask script expects local port 5001.");
                return;
            }
            if (healthy()) {
                log.info("Python server already running; reusing existing server.");
                return;
            }
            Path file = Path.of(script).toAbsolutePath().normalize();
            if (!Files.isRegularFile(file)) {
                log.error("Python script not found: {}", file);
                return;
            }
            ProcessBuilder builder = new ProcessBuilder(executable, "-u", file.toString());
            builder.directory(file.getParent().toFile());
            builder.redirectErrorStream(true);
            builder.redirectOutput(ProcessBuilder.Redirect.INHERIT);
            builder.environment().put("PYTHONIOENCODING", "UTF-8");
            ownedProcess = builder.start();
            for (int i = 0; i < 30; i++) {
                if (!ownedProcess.isAlive()) {
                    log.error("Python exited with code {}", ownedProcess.exitValue());
                    return;
                }
                if (healthy()) {
                    log.info("Python try-on server ready: {}", aiUrl);
                    return;
                }
                Thread.sleep(500);
            }
            log.warn("Python started but health check has not succeeded yet.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("Python startup interrupted.");
        } catch (Exception e) {
            log.error("Cannot start Python try-on server: {}", e.getMessage());
        }
    }

    @PreDestroy
    public synchronized void stopPython() {
        if (ownedProcess == null || !ownedProcess.isAlive()) return;
        ownedProcess.destroy();
        try {
            if (!ownedProcess.waitFor(5, TimeUnit.SECONDS)) {
                ownedProcess.destroyForcibly();
            }
        } catch (InterruptedException e) {
            ownedProcess.destroyForcibly();
            Thread.currentThread().interrupt();
        }
        log.info("Python try-on server stopped.");
    }
}
