package com.superandroid.core.privilege;

/**
 * Typed AIDL IPC contract for privileged Shizuku (shell UID 2000) and Root helpers.
 * Never accepts raw shell command strings; every RPC validates inputs against hard-blocked denylists.
 */
interface ISuperPrivilegedService {
    void destroy();
    int trimCaches(long freeBytesTarget);
    int uninstallPackageUser0(String packageName, boolean keepData);
    int installExistingPackage(String packageName);
    int setPackageEnabled(String packageName, boolean enabled);
    int compilePackageSpeedProfile(String packageName);
    int runFstrim();
    String[] listDirectory(String path);
}
