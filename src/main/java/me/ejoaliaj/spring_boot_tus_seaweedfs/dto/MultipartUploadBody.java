package me.ejoaliaj.spring_boot_tus_seaweedfs.dto;

import lombok.*;
import org.springframework.web.multipart.MultipartFile;

@Getter
@Setter
@ToString
@NoArgsConstructor
@AllArgsConstructor
public class MultipartUploadBody {

    private MultipartFile file;

    private String fileName;

    private String title;
}
