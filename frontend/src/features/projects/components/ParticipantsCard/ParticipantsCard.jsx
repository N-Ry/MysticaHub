import {useState} from "react";
import {Dropdown} from "react-bootstrap";
import {changeOwner, putMember, removeMember} from "../../../../api/projectApi.js";
import Badge from "../../../../components/common/Badge/Badge.jsx";
import {Button} from "../../../../components/common/Buttons/Buttons.jsx";
import Card from "../../../../components/common/Card/Card.jsx";
import {ExclamationModal} from "../../../../components/common/Modal/Modals.jsx";
import ItemDropdownMenu from "../../../../components/common/Table/ItemDropdownMenu/ItemDropdownMenu.jsx";
import UserInfo from "../../../../components/common/User/UserInfo/UserInfo.jsx";
import {useAuth} from "../../../../context/AuthContext.jsx";
import {useError} from "../../../../context/ErrorContext.jsx";
import {useSuccess} from "../../../../context/SuccessContext.jsx";
import {useI18n} from "../../../../i18n/index.js";
import {getFriendlyErrorMessage} from "../../../../utils/errorHandler.js";
import AddMemberModal from "../AddMemberModal/AddMemberModal.jsx";
import styles from "./ParticipantsCard.module.css";

// 確認してから行う操作
const CONFIRMATIONS = {
    owner: {titleKey: "projects.makeOwner", messageKey: "projects.ownerConfirm", noteKey: "projects.ownerNote"},
    remove: {titleKey: "projects.remove", messageKey: "projects.removeConfirm"},
    leave: {titleKey: "projects.leave", messageKey: "projects.leaveConfirm"},
};

/** 参加者の一覧と、追加・役割の変更・削除 */
export default function ParticipantsCard({project, className, bodyClassName, onChange}) {
    const {t, tRich} = useI18n();
    const {user: currentUser} = useAuth();
    const {showError} = useError();
    const {showSuccess} = useSuccess();
    const [isAdding, setIsAdding] = useState(false);
    const [isSubmitting, setIsSubmitting] = useState(false);
    const [confirmation, setConfirmation] = useState(null); // {type, user}

    const submit = async (request, message) => {
        setIsSubmitting(true);
        try {
            onChange(await request());
            setConfirmation(null);
            showSuccess(message);
        } catch (error) {
            showError(getFriendlyErrorMessage(error));
        } finally {
            setIsSubmitting(false);
        }
    };

    const add = (user) => submit(
        () => putMember(project.id, user.id, "MEMBER"),
        t("projects.memberAdded", {name: user.displayName}),
    );

    const changeRole = (user, role) => submit(
        () => putMember(project.id, user.id, role),
        t("projects.roleChanged", {name: user.displayName, role: t(`projects.roles.${role}`)}),
    );

    const confirm = () => {
        const {type, user} = confirmation;
        const name = user.displayName;

        if (type === "owner") {
            return submit(() => changeOwner(project.id, user.id), t("projects.ownerChanged", {name}));
        }
        return submit(
            () => removeMember(project.id, user.id),
            type === "leave" ? t("projects.left") : t("projects.memberRemoved", {name}),
        );
    };

    const renderMenu = ({user, role}) => {
        const isManager = role === "MANAGER";
        const isSelf = user.id === currentUser?.id;
        const canRemove = project.canAdminister || (project.canEdit && !isManager);
        if (!isSelf && !canRemove) return null;

        const removal = isSelf ? "leave" : "remove";
        return (
            <ItemDropdownMenu
                id={`member-${user.id}`}
                label={t("projects.memberActions", {name: user.displayName})}
                isInScrollArea
            >
                {project.canAdminister && (
                    <>
                        <Dropdown.Item
                            disabled={isSubmitting}
                            onClick={() => changeRole(user, isManager ? "MEMBER" : "MANAGER")}
                        >
                            {t(isManager ? "projects.makeMember" : "projects.makeManager")}
                        </Dropdown.Item>
                        <Dropdown.Item onClick={() => setConfirmation({type: "owner", user})}>
                            {t("projects.makeOwner")}
                        </Dropdown.Item>
                        <Dropdown.Divider/>
                    </>
                )}
                <Dropdown.Item className="text-danger" onClick={() => setConfirmation({type: removal, user})}>
                    {t(`projects.${removal}`)}
                </Dropdown.Item>
            </ItemDropdownMenu>
        );
    };

    const view = confirmation && CONFIRMATIONS[confirmation.type];

    return (
        <Card
            title={t("projects.participants")}
            mutedHeader
            className={className}
            bodyClassName={bodyClassName}
            actions={project.canEdit && (
                <Button variant="secondary" size="sm" onClick={() => setIsAdding(true)}>
                    <i className="bi bi-person-plus"></i> {t("projects.addMember")}
                </Button>
            )}
        >
            <ul className={styles.list}>
                {project.owner && (
                    <li className={styles.row}>
                        <div className={styles.user}><UserInfo user={project.owner}/></div>
                        <Badge>{t("projects.roles.OWNER")}</Badge>
                        <span className={styles.menu}></span>
                    </li>
                )}
                {project.members.map((member) => (
                    <li key={member.user.id} className={styles.row}>
                        <div className={styles.user}><UserInfo user={member.user}/></div>
                        <Badge variant={member.role === "MANAGER" ? "warning" : "neutral"}>
                            {t(`projects.roles.${member.role}`)}
                        </Badge>
                        <div className={styles.menu}>{renderMenu(member)}</div>
                    </li>
                ))}
            </ul>

            {isAdding && (
                <AddMemberModal
                    project={project}
                    isSubmitting={isSubmitting}
                    onAdd={add}
                    onClose={() => setIsAdding(false)}
                />
            )}

            {view && (
                <ExclamationModal
                    isOpen
                    title={t(view.titleKey)}
                    confirmDisabled={isSubmitting}
                    confirmButtonText={t(view.titleKey)}
                    onConfirm={confirm}
                    onCancel={() => setConfirmation(null)}
                    size="sm"
                >
                    <p>
                        {tRich(view.messageKey, {
                            name: <strong key="name">{confirmation.user.displayName}</strong>,
                        })}
                    </p>
                    {view.noteKey && <p>{t(view.noteKey)}</p>}
                </ExclamationModal>
            )}
        </Card>
    );
}
