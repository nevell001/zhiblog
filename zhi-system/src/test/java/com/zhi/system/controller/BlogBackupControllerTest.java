package com.zhi.system.controller;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.zhi.system.domain.BlogBackupFile;
import com.zhi.system.domain.BlogBackupTask;
import com.zhi.system.service.IBlogBackupService;

@WebMvcTest(controllers = BlogBackupController.class)
@ActiveProfiles("test")
@AutoConfigureMockMvc(addFilters = false)
class BlogBackupControllerTest
{
    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private IBlogBackupService blogBackupService;

    @Test
    void listBackups() throws Exception
    {
        when(blogBackupService.listBackups()).thenReturn(List.of(new BlogBackupFile("a.zip", 12L, 1L)));

        mockMvc.perform(get("/system/backup/list"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data[0].name").value("a.zip"));
    }

    @Test
    void createBackup() throws Exception
    {
        BlogBackupTask task = new BlogBackupTask("t1", BlogBackupTask.PENDING, 0, "等待执行");
        when(blogBackupService.createBackupAsync()).thenReturn(task);

        mockMvc.perform(post("/system/backup/create"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.id").value("t1"))
            .andExpect(jsonPath("$.data.status").value("PENDING"));
    }

    @Test
    void queryBackupTask() throws Exception
    {
        BlogBackupTask task = new BlogBackupTask("t1", BlogBackupTask.RUNNING, 45, "正在打包上传文件");
        when(blogBackupService.getBackupTask("t1")).thenReturn(task);

        mockMvc.perform(get("/system/backup/tasks/t1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.progress").value(45))
            .andExpect(jsonPath("$.data.status").value("RUNNING"));
    }

    @Test
    void restoreBackup() throws Exception
    {
        BlogBackupTask task = new BlogBackupTask("r1", BlogBackupTask.PENDING, 0, "等待执行");
        when(blogBackupService.restoreBackupAsync("a.zip", "RESTORE")).thenReturn(task);

        mockMvc.perform(post("/system/backup/restore")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"fileName\":\"a.zip\",\"confirm\":\"RESTORE\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.id").value("r1"));

        verify(blogBackupService).restoreBackupAsync("a.zip", "RESTORE");
    }

    @Test
    void downloadBackup() throws Exception
    {
        when(blogBackupService.loadBackup(anyString()))
            .thenReturn(new ByteArrayResource("zip-data".getBytes(StandardCharsets.UTF_8)));

        mockMvc.perform(get("/system/backup/download/a.zip"))
            .andExpect(status().isOk())
            .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("a.zip")))
            .andExpect(content().bytes("zip-data".getBytes(StandardCharsets.UTF_8)));
    }
}
