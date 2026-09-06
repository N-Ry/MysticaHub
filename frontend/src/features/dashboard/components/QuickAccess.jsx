const quickAccessItems = [
    {
        id: 1,
        name: "Documents",
        icon: "bi-folder",
        count: 24
    },
    {
        id: 2,
        name: "Projects",
        icon: "bi-folder",
        count: 12
    },
    {
        id: 3,
        name: "Images",
        icon: "bi-image",
        count: 38
    },
    {
        id: 4,
        name: "Downloads",
        icon: "bi-download",
        count: 16
    }
];

function QuickAccess() {
    return (
        <section className="dashboard-section">
            <div className="section-header">
                <div>
                    <h2 className="section-title">
                        Quick Access
                    </h2>
                    <p className="section-description">
                        Frequently accessed folders
                    </p>
                </div>

                <button className="section-link">
                    View all
                    <i className="bi bi-arrow-right ms-1"></i>
                </button>
            </div>

            <div className="quick-access-grid">
                {quickAccessItems.map((item) => (
                    <div key={item.id} className="quick-access-card">
                        <div className="quick-access-icon">
                            <i className={`bi ${item.icon}`}></i>
                        </div>

                        <div className="quick-access-info">
                            <h3>
                                {item.name}
                            </h3>
                            <span>
                                {item.count} files
                            </span>
                        </div>

                        <button className="quick-access-menu">
                            <i className="bi bi-three-dots-vertical"></i>
                        </button>
                    </div>
                ))}
            </div>
        </section>
    );
}

export default QuickAccess;
