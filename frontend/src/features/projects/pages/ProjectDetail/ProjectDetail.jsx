import {lazy, Suspense, useEffect, useState} from "react";
import {Link, Navigate, useNavigate, useParams, useSearchParams} from "react-router-dom";
import {deleteProject, getProject, updateProject} from "../../../../api/projectApi.js";
import Badge from "../../../../components/common/Badge/Badge.jsx";
import {Button, CancelButton, SubmitButton} from "../../../../components/common/Buttons/Buttons.jsx";
import Card from "../../../../components/common/Card/Card.jsx";
import {ExclamationModal} from "../../../../components/common/Modal/Modals.jsx";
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

const TABS = [
    {id: "overview", icon: "bi-info-circle"},
    {id: "roadmap", icon: "bi-diagram-3"},
];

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
    const [searchParams] = useSearchParams();
    const {showError} = useError();
    const {showSuccess} = useSuccess();
    const [project, setProject] = useState(null);
    const [errorMessage, setErrorMessage] = useState(null);
    const [editing, setEditing] = useState(null); // 編集を始めたときのプロジェクト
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

    // 再読み込みや共有で同じ画面を開けるよう、タブは URL に持つ
    const requestedTab = searchParams.get("tab");
    const activeTab = TABS.some((tab) => tab.id === requestedTab) ? requestedTab : TABS[0].id;
    const isOverview = activeTab === "overview";

    const refresh = async () => {
        try {
            setProject(await getProject(id));
        } catch (error) {
            console.error(error);
        }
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
            actions={!(isOverview && editing) && (
                <>
                    <Button variant="secondary" onClick={() => navigate("/projects")}>
                        <i className="bi bi-arrow-left"></i> {t("projects.backToList")}
                    </Button>
                    {isOverview && project && (
                        <Button variant="secondary" onClick={() => navigate(`/files?project=${project.id}`)}>
                            <i className="bi bi-folder2-open"></i> {t("projects.viewFiles")}
                        </Button>
                    )}
                    {isOverview && project?.canAdminister && (
                        <Button variant="danger" onClick={() => setIsDeleting(true)}>
                            <i className="bi bi-trash"></i> {t("common.delete")}
                        </Button>
                    )}
                    {isOverview && project?.canEdit && (
                        <Button onClick={() => setEditing(project)}>
                            <i className="bi bi-pencil"></i> {t("common.edit")}
                        </Button>
                    )}
                </>
            )}
        >
            {project && (
                <nav className={styles.tabs} aria-label={t("projects.tabs.label")}>
                    {TABS.map((tab) => (
                        <Link
                            key={tab.id}
                            to={`?tab=${tab.id}`}
                            replace
                            className={styles.tab}
                            aria-current={activeTab === tab.id ? "page" : undefined}
                        >
                            <i className={`bi ${tab.icon}`}></i> {t(`projects.tabs.${tab.id}`)}
                        </Link>
                    ))}
                </nav>
            )}

            {project && activeTab === "roadmap" && (
                <Suspense fallback={<Card><p className={styles.message} role="status">{t("common.loading")}</p></Card>}>
                    <Roadmap
                        project={project}
                        onStale={refresh}
                        onProgress={(progress) => setProject((current) => ({...current, progress}))}
                    />
                </Suspense>
            )}

            {/* 編集中の内容を失わないよう、ほかのタブを開いている間も隠すだけにする */}
            {project ? (
                <div className={styles.layout} hidden={!isOverview}>
                    <Card title={t(editing ? "projects.editInformation" : "projects.information")} mutedHeader>
                        {editing ? (
                            <ProjectForm project={editing} onSubmit={handleSave}>
                                <div className={styles.actions}>
                                    <CancelButton onClick={() => setEditing(null)} disabled={isSubmitting}>
                                        {t("common.cancel")}
                                    </CancelButton>
                                    <SubmitButton disabled={isSubmitting}>
                                        {isSubmitting ? t("common.saving") : t("common.save")}
                                    </SubmitButton>
                                </div>
                            </ProjectForm>
                        ) : (
                            <ProjectProperties project={project}/>
                        )}
                    </Card>
                    <ParticipantsCard project={project} onChange={setProject}/>
                </div>
            ) : (
                <Card>
                    <p className={styles.message} role={errorMessage ? "alert" : "status"}>
                        {errorMessage ?? t("common.loading")}
                    </p>
                </Card>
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
