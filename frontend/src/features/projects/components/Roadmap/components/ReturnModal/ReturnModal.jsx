import {useState} from "react";
import {Button, SubmitButton} from "../../../../../../components/common/Buttons/Buttons.jsx";
import {Modal} from "../../../../../../components/common/Modal/Modals.jsx";
import {useI18n} from "../../../../../../i18n/index.js";
import formStyles from "../../../ProjectForm/ProjectForm.module.css";

const FORM_ID = "roadmap-return";
const MAX_COMMENT_LENGTH = 2000; // バックエンドの RoadmapReviewRequest と揃える

/** 差し戻しの理由を入力する。開いている間だけマウントする */
export default function ReturnModal({isSubmitting, onSubmit, onClose}) {
    const {t} = useI18n();
    const [comment, setComment] = useState("");

    const handleChange = (event) => {
        setComment(event.target.value);
        // textarea には pattern が使えないため、空白だけの入力をここで知らせる
        event.target.setCustomValidity(event.target.value.trim() ? "" : t("roadmap.returnCommentRequired"));
    };

    const handleSubmit = (event) => {
        event.preventDefault();
        if (!isSubmitting) onSubmit(comment);
    };

    return (
        <Modal
            isOpen
            title={t("roadmap.returnTitle")}
            icon="bi-arrow-return-left"
            size="sm"
            onClose={onClose}
            closeOnEscape={false}
            footer={
                <>
                    <Button variant="secondary" onClick={onClose}>{t("common.cancel")}</Button>
                    <SubmitButton form={FORM_ID} disabled={isSubmitting}>{t("roadmap.returnTask")}</SubmitButton>
                </>
            }
        >
            <form id={FORM_ID} className={formStyles.form} onSubmit={handleSubmit}>
                <label className={formStyles.field}>
                    {t("roadmap.returnComment")}
                    <textarea
                        rows="5"
                        value={comment}
                        onChange={handleChange}
                        className={formStyles.control}
                        maxLength={MAX_COMMENT_LENGTH}
                        placeholder={t("roadmap.returnCommentPlaceholder")}
                        required
                    />
                </label>
            </form>
        </Modal>
    );
}
