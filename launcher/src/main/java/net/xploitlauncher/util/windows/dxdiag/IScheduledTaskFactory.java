package net.xploitlauncher.util.windows.dxdiag;

import java.util.concurrent.Future;

interface IScheduledTaskFactory {
    Future<DxDiagReport> getScheduledTask();
}
