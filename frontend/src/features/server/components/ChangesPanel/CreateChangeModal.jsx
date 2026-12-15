import {useMemo, useState} from "react";
import {createChange} from "../../../../api/changeApi.js";
import {Button, SubmitButton} from "../../../../components/common/Buttons/Buttons.jsx";
import {Modal} from "../../../../components/common/Modal/Modals.jsx";
import {useError} from "../../../../context/ErrorContext.jsx";
import {useI18n} from "../../../../i18n/index.js";
import {DIMENSIONS, isOverlapping, isTooLarge, MAX_RANGE_SIZE, toChunkRange} from "../../../../utils/worldChange.js";
import {getWorldErrorMessage} from "../../../../utils/worldErrors.js";
import MapPicker from "./MapPicker.jsx";
import styles from "./ChangesPanel.module.css";

const FORM_ID = "create-change-form";
const ACTIVE_STATUSES = ["RESERVED", "CHECKING", "SUBMITTED", "APPROVED"];
const COORDINATES = ["x1", "z1", "x2", "z2"];
const EMPTY_FORM = {title: "", dimension: "OVERWORLD", x1: "", z1: "", x2: "", z2: ""};

/** 作業する範囲の予約。地図と座標のどちらでも指定できる */
export default function CreateChangeModal({changes, onClose, onCreated}) {
    const {t} = useI18n();
    const {showError} = useError();
    const [form, setForm] = useState(EMPTY_FORM);
    const [isSaving, setIsSaving] = useState(false);

    const handleChange = ({target: {name, value}}) => setForm((current) => ({...current, [name]: value}));

    const points = Object.fromEntries(COORDINATES.map((name) => [name, Number(form[name])]));
    const hasRange = COORDINATES.every((name) => form[name] !== "" && Number.isInteger(points[name]));

    const range = hasRange ? toChunkRange(points) : null;

    const reservations = useMemo(() => changes.filter((change) =>
        change.dimension === form.dimension && ACTIVE_STATUSES.includes(change.status)), [changes, form.dimension]);
    const overlapped = range && reservations.find((reservation) => isOverlapping(range, reservation));
    const isOversized = range !== null && isTooLarge(range);

    const handleSelect = ({minX, minZ, maxX, maxZ}) =>
        setForm((current) => ({...current, x1: minX, z1: minZ, x2: maxX, z2: maxZ}));

    const handleSubmit = async (event) => {
        event.preventDefault();
        setIsSaving(true);
        try {
            const {id} = await createChange({title: form.title, dimension: form.dimension, ...points});
            onCreated(id);
        } catch (error) {
            showError(getWorldErrorMessage(error));
            setIsSaving(false);
        }
    };

    return (
        <Modal
            isOpen
            size="lg"
            title={t("changes.createTitle")}
            icon="bi-bounding-box"
            closeOnEscape={false}
            onClose={onClose}
            footer={
                <>
                    <Button variant="secondary" onClick={onClose}>{t("common.cancel")}</Button>
                    <SubmitButton form={FORM_ID} disabled={isSaving || Boolean(overlapped) || isOversized}>{t("changes.reserve")}</SubmitButton>
                </>
            }
        >
            <form id={FORM_ID} className={styles.form} onSubmit={handleSubmit}>
                <p className={styles.note}>{t("changes.createNote")}</p>
                <div className={styles.createLayout}>
                    <MapPicker
                        key={form.dimension}
                        dimension={form.dimension}
                        selection={range}
                        reservations={reservations}
                        onSelect={handleSelect}
                    />
                    <div className={styles.form}>
                        <label className={styles.field}>
                            {t("changes.name")}
                            <input
                                name="title"
                                value={form.title}
                                onChange={handleChange}
                                placeholder={t("changes.namePlaceholder")}
                                maxLength={100}
                                required
                            />
                        </label>
                        <label className={styles.field}>
                            {t("changes.dimension")}
                            <select name="dimension" value={form.dimension} onChange={handleChange}>
                                {DIMENSIONS.map((dimension) => (
                                    <option key={dimension} value={dimension}>{t(`changes.dimensions.${dimension}`)}</option>
                                ))}
                            </select>
                        </label>
                        <div className={styles.coordinates}>
                            {COORDINATES.map((name) => (
                                <label key={name} className={styles.field}>
                                    {t(`changes.corners.${name}`)}
                                    <input type="number" step="1" name={name} value={form[name]} onChange={handleChange} required/>
                                </label>
                            ))}
                        </div>
                        <p className={styles.note}>
                            {range
                                ? t("changes.roundedRange", {range: t("changes.rangeValue", range)})
                                : t("changes.coordinateHint")}
                        </p>
                        {overlapped && (
                            <p className={styles.rangeError} role="alert">{t("changes.overlapWarning", overlapped)}</p>
                        )}
                        {isOversized && (
                            <p className={styles.rangeError} role="alert">{t("changes.tooLargeWarning", {max: MAX_RANGE_SIZE})}</p>
                        )}
                    </div>
                </div>
            </form>
        </Modal>
    );
}
