export default function FileIcon({mimeType}) {
    const getFileIcon = (fileOrType) => {
        const type = typeof fileOrType === 'string' ? fileOrType : fileOrType?.type;

        if (!type) return 'bi-file-earmark';

        if (type.includes('gltf') || type.includes('model')) return 'bi-box';
        if (type === 'application/pdf') return 'bi-file-earmark-pdf';

        return 'bi-file-earmark-image';
    };

    return (
        <i className={`bi ${getFileIcon(mimeType)}`}></i>
    )
}
