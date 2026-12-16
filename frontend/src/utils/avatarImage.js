const AVATAR_SIZE = 256; // バックエンドの AvatarImage と揃える

/** 中央を正方形に切り抜いて縮小し、PNG にする。画像として読めない場合は INVALID_AVATAR のエラーにする */
export async function createAvatarImage(file) {
    let bitmap;
    try {
        bitmap = await createImageBitmap(file);
    } catch {
        throw Object.assign(new Error("Failed to read the image."), {code: "INVALID_AVATAR"});
    }

    const side = Math.min(bitmap.width, bitmap.height);
    const canvas = document.createElement("canvas");
    canvas.width = AVATAR_SIZE;
    canvas.height = AVATAR_SIZE;

    const context = canvas.getContext("2d");
    context.imageSmoothingQuality = "high";
    context.drawImage(
        bitmap,
        (bitmap.width - side) / 2, (bitmap.height - side) / 2, side, side,
        0, 0, AVATAR_SIZE, AVATAR_SIZE,
    );
    bitmap.close();

    return new Promise((resolve) => canvas.toBlob(resolve, "image/png"));
}
