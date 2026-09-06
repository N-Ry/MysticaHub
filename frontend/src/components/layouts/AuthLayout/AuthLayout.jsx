import {Outlet} from "react-router-dom";

export default function AuthLayout(){
    return (
        <div className="container-fluid vh-100 d-flex justify-content-center align-items-center">
            <main className="rounded shadow-lg p-3 bg-body" style={{width: '100%', maxWidth: '480px',}}>
                <Outlet />
            </main>
        </div>
    );
};
