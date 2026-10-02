export function getFriendlyErrorMessage(error) {
    if (!error) {
        return '予期せぬエラーが発生しました';
    }

    const status = error.status;
    const code = error.code;
    const message = error.message || '';

    if (status === 400 || code === 'BAD_REQUEST') {
        return '入力内容に誤りがあります';
    }

    if (status === 401 || code === 'UNAUTHORIZED') {
        return 'セッションが切れました。再度ログインしてください';
    }

    if (status === 403 || code === 'FORBIDDEN') {
        return 'この操作を行う権限がありません';
    }

    if (status === 404 || code === 'NOT_FOUND') {
        return '指定されたリソースが見つかりませんでした';
    }

    if (status === 405 || code === 'METHOD_NOT_ALLOWED') {
        return 'この操作は許可されていません';
    }

    if (status === 409 || code === 'CONFLICT') {
        return '既に登録されている情報と競合しています';
    }

    if (status === 422 || code === 'VALIDATION_ERROR') {
        return '入力内容を確認してください';
    }

    if (status === 429 || code === 'TOO_MANY_REQUESTS') {
        return 'リクエストが多すぎます。しばらくしてから再度お試しください';
    }

    if (status >= 500 && status < 600) {
        return 'サーバーでエラーが発生しました。しばらくしてから再度お試しください';
    }

    if (
        error.name === 'TypeError' &&
        (
            message.includes('Failed to fetch') ||
            message.includes('NetworkError') ||
            message.includes('Load failed')
        )
    ) {
        return 'サーバーとの通信に失敗しました。接続を確認してください';
    }

    if (error.name === 'AbortError') {
        return 'リクエストがキャンセルされました';
    }

    return '予期せぬエラーが発生しました';
}
