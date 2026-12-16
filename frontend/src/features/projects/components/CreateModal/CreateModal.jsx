import {useState} from "react";
import {createProject} from "../../../../api/projectApi.js";
import {Button, SubmitButton} from "../../../../components/common/Buttons/Buttons.jsx";
import {Modal} from "../../../../components/common/Modal/Modals.jsx";
import {useError} from "../../../../context/ErrorContext.jsx";
import {useSuccess} from "../../../../context/SuccessContext.jsx";
import {useI18n} from "../../../../i18n/index.js";
import {getFriendlyErrorMessage} from "../../../../utils/errorHandler.js";
import ProjectForm from "../ProjectForm/ProjectForm.jsx";

const FORM_ID = "create-project";

/** 開くたびに空の状態から始められるよう、開いている間だけマウントする */
export default function CreateModal({onClose, onCreate}) {
    const {t} = useI18n();
    const {showError} = useError();
    const {showSuccess} = useSuccess();
    const [isSubmitting, setIsSubmitting] = useState(false);

    const handleSubmit = async (values) => {
        if (isSubmitting) return;

        setIsSubmitting(true);
        try {
            const project = await createProject(values);
            showSuccess(t("projects.created", {name: project.name}));
            onCreate(project);
        } catch (error) {
            showError(getFriendlyErrorMessage(error));
            setIsSubmitting(false);
        }
    };

    return (
        <Modal
            isOpen
            title={t("projects.createTitle")}
            icon="bi-plus-lg"
            onClose={onClose}
            closeOnEscape={false}
            footer={
                <>
                    <Button variant="secondary" onClick={onClose}>{t("common.cancel")}</Button>
                    <SubmitButton form={FORM_ID} disabled={isSubmitting}>
                        {isSubmitting ? t("projects.creating") : t("projects.create")}
                    </SubmitButton>
                </>
            }
        >
            <ProjectForm id={FORM_ID} onSubmit={handleSubmit}/>
        </Modal>
    );
}
