import {useState} from "react";
import Badge from "../../../../components/common/Badge/Badge.jsx";
import {ConfirmationModal} from "../../../../components/common/Modal/Modals.jsx";
import {useI18n} from "../../../../i18n/index.js";
import styles from "./RoleModal.module.css";

// 説明文を用意しているロール
const DESCRIBED_ROLES = ["ADMIN", "MODERATOR", "GUEST"];

/** ロールの変更。開くたびに選び直せるよう、user ごとにマウントする */
export default function RoleModal({user, roles, isSubmitting, onSubmit, onClose}) {
    const {t, tRich} = useI18n();
    const [selected, setSelected] = useState(user.roleName);

    return (
        <ConfirmationModal
            title={t("users.roleTitle")}
            isOpen
            confirmDisabled={isSubmitting || selected === user.roleName}
            confirmButtonText={t("users.roleTitle")}
            onConfirm={() => onSubmit(user, selected)}
            onCancel={onClose}
            size="sm"
        >
            <fieldset className={styles.roles}>
                <legend className={styles.legend}>
                    {tRich("users.rolePrompt", {name: <strong key="name">{user.displayName}</strong>})}
                </legend>
                {roles.map((role) => (
                    <label key={role.name} className={styles.role}>
                        <input
                            type="radio"
                            name="role"
                            value={role.name}
                            checked={role.name === selected}
                            disabled={isSubmitting}
                            onChange={() => setSelected(role.name)}
                        />
                        <span>
                            <span className={styles.name}>
                                {role.displayName ?? role.name}
                                {role.name === user.roleName && <Badge variant="neutral">{t("users.current")}</Badge>}
                            </span>
                            {DESCRIBED_ROLES.includes(role.name) && (
                                <span className={styles.description}>{t(`users.roleDescriptions.${role.name}`)}</span>
                            )}
                        </span>
                    </label>
                ))}
            </fieldset>
            <p className={styles.note}>{t("users.roleNote")}</p>
        </ConfirmationModal>
    );
}
