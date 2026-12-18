package app.lokey0905.backupcalling;

// 在 Shizuku 的 UserService 程序內執行（shell 或 root 身分）。
interface IShellService {

    // Shizuku 保留的 transaction code，用於結束 UserService 程序。
    void destroy() = 16777114;

    // 回傳 [exitCode, stdout, stderr, stdoutTruncated("1"/"0"), timedOut("1"/"0")]
    String[] exec(String command, long timeoutMs) = 1;

    // 以原始位元組寫入檔案（不加 BOM）。成功回傳 null，失敗回傳錯誤訊息。
    String writeFile(String path, in byte[] data) = 2;

    int getUid() = 3;
}
