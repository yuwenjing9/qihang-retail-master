package cn.qihangerp.erp.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.file.Path;

/**
 * 本地图片上传目录映射：/profile/upload/** -> ${user.dir}/uploads/
 * 未配置七牛云时使用，保证本地/离线环境商品图片可正常上传与展示。
 */
@Configuration
public class LocalUploadConfig implements WebMvcConfigurer {

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        String dir = Path.of(System.getProperty("user.dir"), "uploads")
                .toAbsolutePath().normalize().toString().replace('\\', '/');
        if (!dir.endsWith("/")) dir += "/";
        registry.addResourceHandler("/profile/upload/**")
                .addResourceLocations("file:" + dir);
    }
}
