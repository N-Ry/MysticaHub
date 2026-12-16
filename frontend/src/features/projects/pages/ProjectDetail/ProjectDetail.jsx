import {lazy, Suspense, useEffect, useState} from "react";
import {Navigate, useNavigate, useParams} from "react-router-dom";
import {deleteProject, getProject, updateProject} from "../../../../api/projectApi.js";
import Badge from "../../../../components/common/Badge/Badge.jsx";
import {Button, SubmitButton} from "../../../../components/common/Buttons/Buttons.jsx";
import Card from "../../../../components/common/Card/Card.jsx";
import {ExclamationModal, Modal} from "../../../../components/common/Modal/Modals.jsx";
import Page from "../../../../components/layouts/Page/Page.jsx";
import {useError} from "../../../../context/ErrorContext.jsx";
import {useSuccess} from "../../../../context/SuccessContext.jsx";
import {useI18n} from "../../../../i18n/index.js";
import {getFriendlyErrorMessage} from "../../../../utils/errorHandler.js";
import {formatProjectDate, isOverdue} from "../../../../utils/project.js";
import ParticipantsCard from "../../components/ParticipantsCard/ParticipantsCard.jsx";
import ProjectForm from "../../components/ProjectForm/ProjectForm.jsx";
import ProjectProgress from "../../components/ProjectProgress/ProjectProgress.jsx";
import ProjectStatusBadge from "../../components/ProjectStatusBadge/ProjectStatusBadge.jsx";
import styles from "./ProjectDetail.module.css";

// グラフのライブラリが大きいため、開いたときに読み込む
const Roadmap = lazy(() => import("../../components/Roadmap/Roadmap.jsx"));

const FORM_ID = "edit-project";

export default function ProjectDetail() {
    const {id} = useParams();

    if (!/^\d+$/.test(id)) {
        return <Navigate to="/projects" replace/>;
    }

    // key で別のプロジェクトへの遷移時に状態をリセットする
    return <ProjectDetailContent key={id} id={id}/>;
}

function ProjectDetailContent({id}) {
    const {t, tRich} = useI18n();
    const navigate = useNavigate();
    const {showError} = useError();
    const {showSuccess} = useSuccess();
    const [project, setProject] = useState(null);
    const [errorMessage, setErrorMessage] = useState(null);
    const [editing, setEditing] = useState(null); // 編集を始めたときのプロジェクト
    const [detailsContainer, setDetailsContainer] = useState(null); // 選んだ項目の詳細を表示する要素
    const [participantsVersion, setParticipantsVersion] = useState(0);
    const [isDeleting, setIsDeleting] = useState(false); // 削除の確認中
    const [isSubmitting, setIsSubmitting] = useState(false);

    useEffect(() => {
        let ignore = false;

        getProject(id)
            .then((data) => {
                if (!ignore) setProject(data);
            })
            .catch((error) => {
                if (!ignore) setErrorMessage(getFriendlyErrorMessage(error));
            });

        return () => {
            ignore = true;
        };
    }, [id]);

    const refresh = async () => {
        try {
            setProject(await getProject(id));
        } catch (error) {
            console.error(error);
        }
    };

    const handleParticipantsChange = (updated) => {
        setProject(updated);
        // 外した人の担当と、自分の権限が変わる
        setParticipantsVersion((version) => version + 1);
    };

    const reloadAfterConflict = async () => {
        try {
            setProject(await getProject(id));
            setEditing(null);
            showError(t("projects.conflict"));
        } catch (error) {
            showError(getFriendlyErrorMessage(error));
        }
    };

    const handleSave = async (values) => {
        if (isSubmitting) return;

        setIsSubmitting(true);
        try {
            setProject(await updateProject(id, values, editing.version));
            setEditing(null);
            showSuccess(t("projects.updated"));
        } catch (error) {
            if (error.status === 409) {
                await reloadAfterConflict();
            } else {
                showError(getFriendlyErrorMessage(error));
            }
        } finally {
            setIsSubmitting(false);
        }
    };

    const handleDelete = async () => {
        setIsSubmitting(true);
        try {
            await deleteProject(id);
            showSuccess(t("projects.deleted", {name: project.name}));
            navigate("/projects", {replace: true});
        } catch (error) {
            showError(getFriendlyErrorMessage(error));
            setIsSubmitting(false);
        }
    };

    return (
        <Page
            title={project?.name ?? t("projects.detailTitle")}
            heading={<span className={styles.heading}>{project?.name ?? t("projects.detailTitle")}</span>}
            className={styles.page}
            actions={
                <>
                    <Button variant="secondary" onClick={() => navigate("/projects")}>
                        <i className="bi bi-arrow-left"></i> {t("projects.backToList")}
                    </Button>
                    {project && (
                        <Button variant="secondary" onClick={() => navigate(`/files?project=${project.id}`)}>
                            <i className="bi bi-folder2-open"></i> {t("projects.viewFiles")}
                        </Button>
                    )}
                    {project?.canAdminister && (
                        <Button variant="danger" onClick={() => setIsDeleting(true)}>
                            <i className="bi bi-trash"></i> {t("common.delete")}
                        </Button>
                    )}
                </>
            }
        >
            {project ? (
                <div className={styles.layout}>
                    <div className={styles.roadmap}>
                        <Suspense
                            fallback={
                                <Card fill><p className={styles.message} role="status">{t("common.loading")}</p></Card>
                            }
                        >
                            <Roadmap
                                project={project}
                                participantsVersion={participantsVersion}
                                detailsContainer={detailsContainer}
                                onStale={refresh}
                                onProgress={(progress) => setProject((current) => ({...current, progress}))}
                            />
                        </Suspense>
                    </div>

                    <ParticipantsCard
                        project={project}
                        className={styles.participants}
                        bodyClassName={styles.scroll}
                        onChange={handleParticipantsChange}
                    />

                    <div className={styles.details}>
                        {/* ロードマップで選んだ項目の詳細が入る。入っている間は、下のプロジェクト情報を隠す */}
                        <div ref={setDetailsContainer} className={styles.nodeDetails}></div>
                        <Card
                            title={t("projects.information")}
                            mutedHeader
                            className={styles.information}
                            bodyClassName={styles.scroll}
                            actions={project.canEdit && (
                                <Button variant="secondary" size="sm" onClick={() => setEditing(project)}>
                                    <i className="bi bi-pencil"></i> {t("common.edit")}
                                </Button>
                            )}
                        >
                            <ProjectProperties project={project}/>
                        </Card>
                    </div>
                </div>
            ) : (
                <Card>
                    <p className={styles.message} role={errorMessage ? "alert" : "status"}>
                        {errorMessage ?? t("common.loading")}
                    </p>
                </Card>
            )}

            {editing && (
                <Modal
                    isOpen
                    title={t("projects.editInformation")}
                    icon="bi-pencil"
                    onClose={() => setEditing(null)}
                    closeOnEscape={false}
                    footer={
                        <>
                            <Button variant="secondary" onClick={() => setEditing(null)}>{t("common.cancel")}</Button>
                            <SubmitButton form={FORM_ID} disabled={isSubmitting}>
                                {isSubmitting ? t("common.saving") : t("common.save")}
                            </SubmitButton>
                        </>
                    }
                >
                    <ProjectForm id={FORM_ID} project={editing} onSubmit={handleSave}/>
                </Modal>
            )}

            <ExclamationModal
                title={t("common.delete")}
                isOpen={isDeleting}
                confirmDisabled={isSubmitting}
                confirmButtonText={isSubmitting ? t("common.deleting") : t("common.delete")}
                onConfirm={handleDelete}
                onCancel={() => setIsDeleting(false)}
                size="sm"
            >
                <p>{tRich("projects.deleteConfirm", {name: <strong key="name">{project?.name}</strong>})}</p>
                <p>{t("projects.deleteNote")}</p>
                <p>{t("common.irreversible")}</p>
            </ExclamationModal>
        </Page>
    );
}

function ProjectProperties({project}) {
    const {t, locale} = useI18n();
    const formatDate = (date) => date ? formatProjectDate(date, locale) : t("common.notSet");

    return (
        <dl className={styles.properties}>
            <div className={styles.property}>
                <dt>{t("projects.status")}</dt>
                <dd><ProjectStatusBadge status={project.status}/></dd>
            </div>
            <div className={styles.property}>
                <dt>{t("projects.progress")}</dt>
                <dd><ProjectProgress progress={project.progress}/></dd>
            </div>
            <div className={styles.property}>
                <dt>{t("projects.startDate")}</dt>
                <dd>{formatDate(project.startDate)}</dd>
            </div>
            <div className={styles.property}>
                <dt>{t("projects.dueDate")}</dt>
                <dd>
                    {formatDate(project.dueDate)}{" "}
                    {isOverdue(project) && <Badge variant="danger">{t("projects.overdue")}</Badge>}
                </dd>
            </div>
            {project.createdAt && (
                <div className={styles.property}>
                    <dt>{t("projects.createdAt")}</dt>
                    <dd>{new Date(project.createdAt).toLocaleString(locale)}</dd>
                </div>
            )}
            <div className={styles.description}>
                <dt>{t("projects.description")}</dt>
                <dd>{project.description || t("common.none")}</dd>
            </div>
        </dl>
    );
}
