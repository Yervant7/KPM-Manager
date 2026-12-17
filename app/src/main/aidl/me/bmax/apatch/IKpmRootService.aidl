package me.bmax.apatch;

import android.os.Bundle;

interface IKpmRootService {
    boolean isRoot();
    boolean isReady(String superKey);
    long getKernelPatchVersion(String superKey);
    String getKernelPatchBuildTime(String superKey);
    long getModuleCount(String superKey);
    String listModules(String superKey);
    String getModuleInfo(String superKey, String moduleName);
    long loadModule(String superKey, String modulePath, String args);
    long unloadModule(String superKey, String moduleName);
    Bundle controlModule(String superKey, String moduleName, String controlArg);
}
