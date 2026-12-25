package cn.qihangerp.erp.controller.sys;

import cn.qihangerp.common.AjaxResult;
import cn.qihangerp.common.utils.FileUtils;
import com.alibaba.fastjson2.JSONObject;
import com.qiniu.common.QiniuException;
import com.qiniu.common.Zone;
import com.qiniu.http.Response;
import com.qiniu.storage.Configuration;
import com.qiniu.storage.UploadManager;
import com.qiniu.util.Auth;
import org.apache.commons.lang3.StringUtils;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Properties;
import java.util.UUID;

@RestController
public class ImageUploadController {

    @RequestMapping("/sys-api/images/upload")
    public AjaxResult uploadImage(MultipartFile file) throws IOException {
        if (file == null || file.isEmpty()) return AjaxResult.error(400, "请选择图片");
        String originalName = file.getOriginalFilename();
        if (originalName == null || !originalName.contains(".")) return AjaxResult.error(400, "不支持的图片格式");
        String fileSuffix = originalName.substring(originalName.lastIndexOf(".") + 1);
        ArrayList<String> allowed = new ArrayList<>();
        allowed.add("gif");
        allowed.add("jpg");
        allowed.add("jpeg");
        allowed.add("png");
        if (!allowed.contains(fileSuffix.toLowerCase())) return AjaxResult.error(400, "不支持的图片格式");

        Properties properties = loadProperties();
        String qiniu_img_domain = properties.getProperty("qiniu_img_domain");
        String qiniu_access_key = properties.getProperty("qiniu_access_key");
        String qiniu_secret_key = properties.getProperty("qiniu_secret_key");
        String qiniu_bucket = properties.getProperty("qiniu_bucket");

        // 未配置七牛云时自动降级为本地磁盘存储，保证本地/离线环境可用
        boolean qiniuReady = StringUtils.isNotBlank(qiniu_img_domain)
                && StringUtils.isNotBlank(qiniu_access_key)
                && StringUtils.isNotBlank(qiniu_secret_key)
                && StringUtils.isNotBlank(qiniu_bucket);
        if (!qiniuReady) {
            return saveToLocal(file, fileSuffix.toLowerCase(), originalName);
        }

        Auth auth = Auth.create(qiniu_access_key, qiniu_secret_key);
        String upToken = auth.uploadToken(qiniu_bucket);
        Configuration cfg = new Configuration(Zone.zone0());
        UploadManager uploadManager = new UploadManager(cfg);
        try {
            Response response = uploadManager.put(file.getInputStream(), null, upToken, null, null);
            var res = JSONObject.parseObject(response.bodyString());
            String url = qiniu_img_domain + res.getString("key");
            AjaxResult ajax = AjaxResult.success();
            ajax.put("url", url);
            ajax.put("fileName", originalName);
            ajax.put("newFileName", FileUtils.getName(originalName));
            ajax.put("originalFilename", originalName);
            return ajax;
        } catch (QiniuException ex) {
            Response r = ex.response;
            System.err.println(r.toString());
            try {
                return AjaxResult.error(500, r.bodyString());
            } catch (QiniuException ex2) {
                return AjaxResult.error(500, "图片上传错误");
            }
        } catch (IOException e) {
            e.printStackTrace();
            return AjaxResult.error(400, "图片格式错误");
        }
    }

    private Properties loadProperties() {
        Properties properties = new Properties();
        try (InputStream in = getClass().getClassLoader().getResourceAsStream("config.properties")) {
            if (in != null) properties.load(in);
        } catch (IOException ignored) {
        }
        return properties;
    }

    private AjaxResult saveToLocal(MultipartFile file, String suffix, String originalName) throws IOException {
        String datePath = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy/MM/dd"));
        String newName = UUID.randomUUID().toString().replace("-", "") + "." + suffix;
        Path targetDir = Path.of(System.getProperty("user.dir"), "uploads", datePath);
        Files.createDirectories(targetDir);
        Files.copy(file.getInputStream(), targetDir.resolve(newName), StandardCopyOption.REPLACE_EXISTING);
        String url = "/profile/upload/" + datePath + "/" + newName;
        AjaxResult ajax = AjaxResult.success();
        ajax.put("url", url);
        ajax.put("fileName", originalName);
        ajax.put("newFileName", newName);
        ajax.put("originalFilename", originalName);
        return ajax;
    }
}
