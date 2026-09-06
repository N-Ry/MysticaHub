import React, { useState } from 'react';
import styles from './FileManager.module.css';

export default function FileManager() {
    const [currentPath] = useState(['root', 'server']);

    const mockFiles = [
        { name: 'world', type: 'folder', size: '-', modified: '2026-09-05 10:00' },
        { name: 'plugins', type: 'folder', size: '-', modified: '2026-09-04 15:30' },
        { name: 'server.properties', type: 'file', size: '2 KB', modified: '2026-09-05 14:20' },
        { name: 'ops.json', type: 'file', size: '1 KB', modified: '2026-09-01 09:00' },
    ];

    return (
        <div className={styles.fileManager}>
            {/* パンくずリスト & アクションボタン */}
            <div className={styles.toolbar}>
                <div className={styles.breadcrumb}>
                    <i className="bi bi-hdd-fill"></i>
                    {currentPath.map((folder, index) => (
                        <span key={index} className={styles.pathItemWrapper}>
                            <span className={styles.pathItem}>{folder}</span>
                            {index < currentPath.length - 1 && <span className={styles.separator}>/</span>}
                        </span>
                    ))}
                </div>
                <div className={styles.actions}>
                    <button className={styles.toolBtn}><i className="bi bi-folder-plus"></i></button>
                    <button className={styles.toolBtn}><i className="bi bi-upload"></i></button>
                </div>
            </div>

            {/* ファイル一覧テーブル */}
            <div className={styles.tableContainer}>
                <table className={styles.fileTable}>
                    <thead>
                    <tr>
                        <th className={styles.colName}>Name</th>
                        <th className={styles.colSize}>Size</th>
                        <th className={styles.colDate}>Modified</th>
                        <th className={styles.colAction}>Actions</th>
                    </tr>
                    </thead>
                    <tbody>
                    {mockFiles.map((file, idx) => (
                        <tr key={idx} className={styles.fileRow}>
                            <td className={styles.colName}>
                                <div className={styles.nameCell}>
                                    {file.type === 'folder' ? (
                                        <i className="bi bi-folder-fill" style={{ color: '#fbbf24', flexShrink: 0 }}></i>
                                    ) : (
                                        <i className="bi bi-file-earmark-text" style={{ color: 'var(--text-secondary)', flexShrink: 0 }}></i>
                                    )}
                                    <span className={styles.fileName} title={file.name}>{file.name}</span>
                                </div>
                            </td>
                            <td className={styles.colSize}>{file.size}</td>
                            <td className={styles.colDate}>{file.modified}</td>
                            <td className={styles.colAction}>
                                <div className={styles.actionButtons}>
                                    {file.type === 'file' && (
                                        <button className={styles.iconBtn} title="Edit">
                                            <i className="bi bi-pencil-square"></i>
                                        </button>
                                    )}
                                    <button className={styles.iconBtn} title="Download">
                                        <i className="bi bi-download"></i>
                                    </button>
                                    <button className={`${styles.iconBtn} ${styles.deleteBtn}`} title="Delete">
                                        <i className="bi bi-trash"></i>
                                    </button>
                                </div>
                            </td>
                        </tr>
                    ))}
                    </tbody>
                </table>
            </div>
        </div>
    );
}
