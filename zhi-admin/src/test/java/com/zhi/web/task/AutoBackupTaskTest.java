package com.zhi.web.task;

import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.zhi.system.service.IBlogBackupService;

@ExtendWith(MockitoExtension.class)
class AutoBackupTaskTest
{
    @Mock
    private IBlogBackupService blogBackupService;

    @InjectMocks
    private AutoBackupTask autoBackupTask;

    @Test
    void createAutoBackupUsesAutoPrefix()
    {
        autoBackupTask.createAutoBackup();
        verify(blogBackupService).createBackupAsync("zhiblog-auto-");
    }

    @Test
    void cleanupUsesConfiguredKeepCount()
    {
        ReflectionTestUtils.setField(autoBackupTask, "autoKeep", 3);
        ReflectionTestUtils.setField(autoBackupTask, "manualKeep", 2);
        autoBackupTask.cleanupAutoBackups();
        verify(blogBackupService).pruneAutoBackups(3);
        verify(blogBackupService).pruneManualBackups(2);
    }
}
