package net.xploitlauncher.util.windows.dxdiag;

import java.util.concurrent.Callable;

public interface TaskFactory {
    Callable<DxDiagReport> createTask();
}
