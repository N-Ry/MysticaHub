import styles from "./ItemDropdownMenu.module.css"
import {Dropdown} from "react-bootstrap";
import React from "react";

export default function ItemDropdownMenu({children, id, label}) {
    const CustomToggle = React.forwardRef(({ children, onClick }, ref) => (
        <button
            ref={ref}
            type="button"
            aria-label={label}
            className="btn btn-link text-secondary p-1 text-decoration-none"
            onClick={(e) => {
                e.preventDefault();
                onClick(e);
            }}
        >
            {children}
        </button>
    ));

    return (
        <Dropdown align="end" className={styles.menuWrapper}>
            <Dropdown.Toggle as={CustomToggle} id={`dropdown-${id}`}>
                <i className="bi bi-three-dots-vertical fs-5"></i>
            </Dropdown.Toggle>

            <Dropdown.Menu className={styles.customDropdownMenu}>
                {children}
            </Dropdown.Menu>
        </Dropdown>
    )
}
