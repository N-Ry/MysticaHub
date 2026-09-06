
export default function Alert({message, type, setter}){
    const renderAlert = (message, type) => {
        return (
            <div className={`alert alert-${type} alert-dismissible fade show`} role="alert">
                <div className="text-center">
                    <span>
                        {message}
                    </span>
                    <button
                        type="button"
                        className="btn-close"
                        onClick={() => setter("")}
                        aria-label="Close"
                    />
                </div>
            </div>
        )
    };

    return (
        <div>
            {message && renderAlert(message, type)}
        </div>
    );
};
