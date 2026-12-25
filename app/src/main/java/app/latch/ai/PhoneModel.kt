package app.latch.ai

/**
 * A model that can be downloaded to the phone. Both are Apache 2.0, need no account, and are pinned
 * to one published version by commit and SHA-256.
 */
enum class PhoneModel(
    val id: String,
    val label: String,
    private val repo: String,
    private val commit: String,
    private val file: String,
    val bytes: Long,
    val sha256: String,
    /** How much memory the phone should have, as Android reports it. */
    val needsRam: Long,
    /** Extra storage the runtime uses once the model has been opened. */
    val workspace: Long,
    val examplesAsChat: Boolean,
) {
    LARGE(
        "qwen3-1.7b", "Qwen3 1.7B", "litert-community/Qwen3-1.7B", "3e71fdc616e563401dead2e0992fbf39c79390f6",
        "Qwen3-1.7B_dynamic_wi4b32_afp32.litertlm", 977_184_032, "2a72330b504a6596d53a2c00923c57173b10f1b83e6a541213ffec08d1fc5de8",
        needsRam = 5_000_000_000, workspace = 975_000_000, examplesAsChat = false,
    ),
    SMALL(
        "qwen3.5-0.8b", "Qwen3.5 0.8B", "litert-community/Qwen3.5-0.8B", "425f6cc475e0144a0aff276beb00f46a5b0218a8",
        "Qwen3.5-0.8B_mixed48_h1024.litertlm", 486_539_264, "61c65dbcaa86461184df1b60a82941c5d3e65fb535411d1b2192ccf222e98b35",
        needsRam = 3_000_000_000, workspace = 1_000_000, examplesAsChat = true,
    );

    val url: String get() = "https://huggingface.co/$repo/resolve/$commit/$file"

    companion object {
        /** The best model a phone with this much memory can run, or null if it can't run any. */
        fun suggestedFor(ram: Long): PhoneModel? = entries.firstOrNull { ram >= it.needsRam }
        fun of(id: String, ram: Long): PhoneModel? = entries.firstOrNull { it.id == id } ?: suggestedFor(ram)
    }
}
