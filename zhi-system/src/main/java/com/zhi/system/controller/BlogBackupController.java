package com.zhi.system.controller;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.zhi.common.annotation.Log;
import com.zhi.common.core.controller.BaseController;
import com.zhi.common.core.domain.AjaxResult;
import com.zhi.common.enums.BusinessType;
import com.zhi.system.service.IBlogBackupService;

/**
 * 全站备份/恢复Controller
 *
 * @author nevell
 */
@RestController
@RequestMapping("/system/backup")
public class BlogBackupController extends BaseController
{
    @Autowired
    private IBlogBackupService blogBackupService;

    /**
     * 备份列表
     */
    @PreAuthorize("@ss.hasPermi('blog:backup:list')")
    @GetMapping("/list")
    public AjaxResult list()
    {
        return success(blogBackupService.listBackups());
    }

    /**
     * 创建备份
     */
    @PreAuthorize("@ss.hasPermi('blog:backup:create')")
    @Log(title = "全站备份", businessType = BusinessType.OTHER)
    @PostMapping("/create")
    public AjaxResult create()
    {
        return success(blogBackupService.createBackupAsync());
    }

    /**
     * 查询备份任务进度
     */
    @PreAuthorize("@ss.hasPermi('blog:backup:list')")
    @GetMapping("/tasks/{taskId}")
    public AjaxResult task(@PathVariable("taskId") String taskId)
    {
        var task = blogBackupService.getBackupTask(taskId);
        return task == null ? error("备份任务不存在") : success(task);
    }

    /**
     * 下载备份
     */
    @PreAuthorize("@ss.hasPermi('blog:backup:list')")
    @Log(title = "全站备份", businessType = BusinessType.OTHER)
    @GetMapping("/download/{fileName}")
    public ResponseEntity<Resource> download(@PathVariable("fileName") String fileName)
    {
        Resource resource = blogBackupService.loadBackup(fileName);
        ContentDisposition disposition = ContentDisposition.attachment()
            .filename(fileName, StandardCharsets.UTF_8)
            .build();
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
            .contentType(MediaType.APPLICATION_OCTET_STREAM)
            .body(resource);
    }

    /**
     * 删除备份
     */
    @PreAuthorize("@ss.hasPermi('blog:backup:remove')")
    @Log(title = "全站备份", businessType = BusinessType.DELETE)
    @DeleteMapping("/{fileName}")
    public AjaxResult delete(@PathVariable("fileName") String fileName)
    {
        return toAjax(blogBackupService.deleteBackup(fileName) ? 1 : 0);
    }

    /**
     * 从备份恢复数据库与上传文件；必须显式传入 RESTORE 确认
     */
    @PreAuthorize("@ss.hasPermi('blog:backup:restore')")
    @Log(title = "全站备份", businessType = BusinessType.OTHER)
    @PostMapping("/restore")
    public AjaxResult restore(@RequestBody Map<String, String> params)
    {
        return success(blogBackupService.restoreBackupAsync(params.get("fileName"), params.get("confirm")));
    }
}
