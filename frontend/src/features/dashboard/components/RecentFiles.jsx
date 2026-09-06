const recentFiles = [
    {
        id: 1,
        name: "Project Specification.pdf",
        type: "PDF",
        size: "2.4 MB",
        modified: "Today, 14:32",
        icon: "bi-file-earmark-pdf"
    },
    {
        id: 2,
        name: "Dashboard Design.fig",
        type: "FIG",
        size: "8.1 MB",
        modified: "Today, 11:20",
        icon: "bi-file-earmark-image"
    },
    {
        id: 3,
        name: "User Data.xlsx",
        type: "XLSX",
        size: "1.2 MB",
        modified: "Yesterday",
        icon: "bi-file-earmark-spreadsheet"
    },
    {
        id: 4,
        name: "Application.java",
        type: "JAVA",
        size: "18 KB",
        modified: "Aug 28",
        icon: "bi-file-earmark-code"
    },
    {
        id: 5,
        name: "Application.java",
        type: "JAVA",
        size: "18 KB",
        modified: "Aug 28",
        icon: "bi-file-earmark-code"
    },
    {
        id: 6,
        name: "Application.java",
        type: "JAVA",
        size: "18 KB",
        modified: "Aug 28",
        icon: "bi-file-earmark-code"
    }
];

function RecentFiles() {
    return (
        <section className="dashboard-card recent-files">
            <div className="card-header">
                <div>
                    <h2 className="card-title">
                        Recent Files
                    </h2>
                    <p className="card-description">
                        Recently accessed files
                    </p>
                </div>
                <button className="section-link">
                    View all
                </button>
            </div>

            <div className="file-list">
                {recentFiles.map((file) => (
                    <div key={file.id} className="file-row">
                        <div className="file-icon">
                            <i className={`bi ${file.icon}`}></i>
                        </div>

                        <div className="file-info">
                            <div className="file-name">
                                {file.name}
                            </div>
                            <div className="file-meta">
                                {file.type} · {file.size}
                            </div>
                        </div>

                        <div className="file-modified">
                            {file.modified}
                        </div>

                        <button className="file-menu">
                            <i className="bi bi-three-dots-vertical"></i>
                        </button>
                    </div>
                ))}
            </div>
        </section>
    );
}

export default RecentFiles;
