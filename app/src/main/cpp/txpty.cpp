#include <jni.h>
#include <string>
#include <fcntl.h>
#include <unistd.h>
#include <termios.h>
#include <sys/ioctl.h>
#include <sys/wait.h>
#include <android/log.h>
#include <cstdlib>
#include <cstring>
#include <vector>

#define LOG_TAG "NativePty"
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)

static int create_pty(int* master_fd, int* slave_fd, char* pts_name_out) {
    *master_fd = open("/dev/ptmx", O_RDWR | O_NOCTTY | O_CLOEXEC);
    if (*master_fd < 0) return -1;
    if (grantpt(*master_fd) != 0 || unlockpt(*master_fd) != 0) {
        close(*master_fd);
        return -1;
    }
    char pts_name[256];
    if (ptsname_r(*master_fd, pts_name, sizeof(pts_name)) != 0) {
        close(*master_fd);
        return -1;
    }
    if (pts_name_out != nullptr) {
        strcpy(pts_name_out, pts_name);
    }
    *slave_fd = open(pts_name, O_RDWR | O_NOCTTY | O_CLOEXEC);
    if (*slave_fd < 0) {
        close(*master_fd);
        return -1;
    }
    return 0;
}

extern "C" JNIEXPORT jint JNICALL
Java_com_example_terminal_NativePty_startProcess(
        JNIEnv* env,
        jobject /* this */,
        jstring cmd,
        jobjectArray args,
        jobjectArray envVars,
        jstring cwd,
        jint rows,
        jint cols,
        jintArray fdArray) {

    __android_log_print(ANDROID_LOG_INFO, "TXPTY", "PRE_FORK_START");

    int master, slave;
    char pts_name[256];
    int pty_res = create_pty(&master, &slave, pts_name);
    __android_log_print(ANDROID_LOG_INFO, "TXPTY", "openpty/create_pty returned %d, master=%d, slave=%d", pty_res, master, slave);
    if (pty_res != 0) {
        LOGE("Failed to create pty");
        return -1;
    }

    struct winsize size = { (unsigned short)rows, (unsigned short)cols, 0, 0 };
    ioctl(slave, TIOCSWINSZ, &size);

    struct termios term;
    tcgetattr(slave, &term);
    term.c_iflag |= IUTF8;
    // Set standard sane terminal settings
    term.c_iflag |= (ICRNL | IXON);
    term.c_oflag |= (OPOST | ONLCR);
    term.c_cflag |= (CREAD | CS8 | HUPCL);
    term.c_lflag |= (ISIG | ICANON | IEXTEN | ECHO | ECHOE | ECHOK | ECHOCTL | ECHOKE);
    tcsetattr(slave, TCSANOW, &term);

    // Extract all strings before fork() to avoid using JNIEnv in the child process.
    const char* c_cwd = env->GetStringUTFChars(cwd, nullptr);
    char* cwd_copy = strdup(c_cwd);
    env->ReleaseStringUTFChars(cwd, c_cwd);

    const char* c_cmd = env->GetStringUTFChars(cmd, nullptr);
    char* cmd_copy = strdup(c_cmd);
    env->ReleaseStringUTFChars(cmd, c_cmd);

    int args_len = env->GetArrayLength(args);
    char** argv_copy = new char*[args_len + 1];
    for (int i = 0; i < args_len; ++i) {
        jstring argStr = (jstring) env->GetObjectArrayElement(args, i);
        const char* c_argStr = env->GetStringUTFChars(argStr, nullptr);
        argv_copy[i] = strdup(c_argStr);
        env->ReleaseStringUTFChars(argStr, c_argStr);
        env->DeleteLocalRef(argStr);
    }
    argv_copy[args_len] = nullptr;

    int env_len = env->GetArrayLength(envVars);
    char** envp_copy = new char*[env_len + 1];
    for (int i = 0; i < env_len; ++i) {
        jstring envStr = (jstring) env->GetObjectArrayElement(envVars, i);
        const char* c_envStr = env->GetStringUTFChars(envStr, nullptr);
        envp_copy[i] = strdup(c_envStr);
        env->ReleaseStringUTFChars(envStr, c_envStr);
        env->DeleteLocalRef(envStr);
    }
    envp_copy[env_len] = nullptr;

    __android_log_print(ANDROID_LOG_INFO, "TXPTY", "PRE_FORK_COMPLETE");

    pid_t pid = fork();
    __android_log_print(ANDROID_LOG_INFO, "TXPTY", "fork() returned %d", pid);
    if (pid < 0) {
        LOGE("Failed to fork");
        close(master);
        close(slave);
        // Free allocated memory
        free(cwd_copy);
        free(cmd_copy);
        for(int i = 0; argv_copy[i] != nullptr; i++) free(argv_copy[i]);
        delete[] argv_copy;
        for(int i = 0; envp_copy[i] != nullptr; i++) free(envp_copy[i]);
        delete[] envp_copy;
        return -1;
    }

    if (pid == 0) { // Child
        close(master);

        pid_t sid = setsid();
        if (sid < 0) {
            _exit(1);
        }
        
        // Android requires opening the pts device explicitly to acquire the controlling terminal
        int fd = open(pts_name, O_RDWR);
        if (fd >= 0) {
            close(slave);
            slave = fd;
        } else {
            _exit(1);
        }
        
        int ioctl_res = ioctl(slave, TIOCSCTTY, 0);
        if (ioctl_res < 0) {
            // Don't abort here just in case it works without TIOCSCTTY
        }

        int dup0 = dup2(slave, 0);
        int dup1 = dup2(slave, 1);
        int dup2_res = dup2(slave, 2);
        if (dup0 < 0 || dup1 < 0 || dup2_res < 0) {
            _exit(1);
        }

        if (slave > 2) {
            close(slave);
        }

        chdir(cwd_copy);

        // Execute the shell
        execve(cmd_copy, argv_copy, envp_copy);

        int err = errno;
        __android_log_print(ANDROID_LOG_ERROR, "TXPTY", "EXECVE_FAILED errno=%d", err);
        __android_log_print(ANDROID_LOG_ERROR, "TXPTY", "[EXECVE FAILED] Executable: %s, errno: %d, message: %s", cmd_copy, err, strerror(err));

        sleep(1);
        _exit(127);
    }

    // Parent processing
    __android_log_print(ANDROID_LOG_INFO, "TXPTY", "PARENT_AFTER_FORK parent_pid=%d child_pid=%d", getpid(), pid);
    __android_log_print(ANDROID_LOG_INFO, "TXPTY", "PARENT closing slave fd %d", slave);
    close(slave);

    jint* fds = env->GetIntArrayElements(fdArray, nullptr);
    fds[0] = master;
    env->ReleaseIntArrayElements(fdArray, fds, 0);

    // Free allocated memory that parent no longer needs
    free(cwd_copy);
    free(cmd_copy);
    for(int i = 0; argv_copy[i] != nullptr; i++) free(argv_copy[i]);
    delete[] argv_copy;
    for(int i = 0; envp_copy[i] != nullptr; i++) free(envp_copy[i]);
    delete[] envp_copy;

    return pid;
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_terminal_NativePty_resize(
        JNIEnv* env,
        jobject /* this */,
        jint fd,
        jint rows,
        jint cols) {
    struct winsize size = { (unsigned short)rows, (unsigned short)cols, 0, 0 };
    ioctl(fd, TIOCSWINSZ, &size);
}

extern "C" JNIEXPORT jint JNICALL
Java_com_example_terminal_NativePty_waitFor(
        JNIEnv* env,
        jobject /* this */,
        jint pid) {
    int status;
    __android_log_print(ANDROID_LOG_INFO, "TXPTY", "WAITPID_START pid=%d", pid);
    pid_t res;
    do {
        res = waitpid(pid, &status, 0);
    } while (res < 0 && errno == EINTR);
    __android_log_print(ANDROID_LOG_INFO, "TXPTY", "WAITPID_END res=%d status=%d errno=%d", res, status, errno);
    if (res < 0) return -1;
    if (WIFEXITED(status)) {
        int exit_code = WEXITSTATUS(status);
        __android_log_print(ANDROID_LOG_INFO, "TXPTY", "WIFEXITED code=%d", exit_code);
        return exit_code;
    }
    if (WIFSIGNALED(status)) {
        int sig = WTERMSIG(status);
        __android_log_print(ANDROID_LOG_INFO, "TXPTY", "WIFSIGNALED sig=%d", sig);
        return sig + 128;
    }
    return status;
}
