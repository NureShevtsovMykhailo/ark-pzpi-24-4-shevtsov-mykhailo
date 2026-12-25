package moodtrace.admin.backup;

import java.io.IOException;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import moodtrace.admin.AdminAuditService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@Slf4j
@RestController
@RequestMapping("/api/admin/backups")
@RequiredArgsConstructor
public class BackupController {
    private final BackupService service;
    private final AdminAuditService audit;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public BackupService.BackupInfo create(@AuthenticationPrincipal UUID adminId) {
        BackupService.BackupInfo info = service.create();
        audit.log(adminId, "BACKUP_CREATED", info.name());
        return info;
    }

    @GetMapping
    public List<BackupService.BackupInfo> list() {
        return service.list();
    }

    @GetMapping("/{name}/download")
    public ResponseEntity<byte[]> download(@AuthenticationPrincipal UUID adminId,
                                           @PathVariable String name) {
        byte[] data = service.download(name);
        audit.log(adminId, "BACKUP_DOWNLOADED", name);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + name + "\"")
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(data);
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public BackupService.BackupInfo upload(@AuthenticationPrincipal UUID adminId,
                                           @RequestPart("file") MultipartFile file) throws IOException {
        BackupService.BackupInfo info = service.upload(file.getBytes());
        audit.log(adminId, "BACKUP_IMPORTED", info.name());
        return info;
    }

    @PostMapping("/{name}/restore")
    public BackupService.RestoreResult restore(@AuthenticationPrincipal UUID adminId,
                                               @PathVariable String name) {
        BackupService.RestoreResult result = service.restore(name);
        audit.log(adminId, "BACKUP_RESTORED", name);
        return result;
    }

    @DeleteMapping("/{name}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal UUID adminId, @PathVariable String name) {
        service.delete(name);
        audit.log(adminId, "BACKUP_DELETED", name);
    }

    /** Щодобова копія та видалення застарілих. */
    @Scheduled(cron = "0 0 3 * * *")
    public void nightly() {
        try {
            service.create();
            service.prune();
        } catch (Exception e) {
            log.error("Nightly backup failed", e);
        }
    }
}
