import {useEffect, useState} from "react";
import {Link, useNavigate} from "react-router-dom";
import {getProjects} from "../../api/projectApi.js";
import Badge from "../../components/common/Badge/Badge.jsx";
import {Button} from "../../components/common/Buttons/Buttons.jsx";
import FilterBar, {FilterField} from "../../components/common/Form/FilterBar/FilterBar.jsx";
import PagingTable from "../../components/common/Table/PagingTable/PagingTable.jsx";
import Avatar from "../../components/common/User/Avatar/Avatar.jsx";
import UserInfo from "../../components/common/User/UserInfo/UserInfo.jsx";
import Page from "../../components/layouts/Page/Page.jsx";
import {useI18n} from "../../i18n/index.js";
import {getFriendlyErrorMessage} from "../../utils/errorHandler.js";
import {formatProjectDate, isOverdue, PROJECT_STATUSES} from "../../utils/project.js";
import CreateModal from "./components/CreateModal/CreateModal.jsx";
import ProjectProgress from "./components/ProjectProgress/ProjectProgress.jsx";
import ProjectStatusBadge from "./components/ProjectStatusBadge/ProjectStatusBadge.jsx";
import styles from "./Projects.module.css";

const PAGE_SIZE = 10;
const MAX_AVATARS = 4;
const NO_FILTERS = {keyword: "", status: "", participation: ""};

export default function Projects() {
    const {t, locale} = useI18n();
    const navigate = useNavigate();
    const [projects, setProjects] = useState(null); // 読み込み中は null
    const [errorMessage, setErrorMessage] = useState(null);
    const [filters, setFilters] = useState(NO_FILTERS);
    const [page, setPage] = useState(1);
    const [isCreating, setIsCreating] = useState(false);

    useEffect(() => {
        let ignore = false;

        getProjects()
            .then((data) => {
                if (!ignore) setProjects(data);
            })
            .catch((error) => {
                if (!ignore) setErrorMessage(getFriendlyErrorMessage(error));
            });

        return () => {
            ignore = true;
        };
    }, []);

    const changeFilters = (changes) => {
        setFilters((current) => ({...current, ...changes}));
        setPage(1);
    };

    const matches = (projects ?? []).filter((project) =>
        project.name.toLowerCase().includes(filters.keyword.toLowerCase())
        && (!filters.status || project.status === filters.status)
        && (!filters.participation || project.joined)
    );
    const visible = matches.slice((page - 1) * PAGE_SIZE, page * PAGE_SIZE);
    const isLoading = !projects && !errorMessage;

    return (
        <Page
            title={t("projects.title")}
            subtitle={t("projects.subtitle")}
            actions={
                <Button onClick={() => setIsCreating(true)}>
                    <i className="bi bi-plus-lg"></i> {t("projects.new")}
                </Button>
            }
        >
            <FilterBar
                placeholder={t("projects.search")}
                onSearch={(keyword) => changeFilters({keyword})}
                filters={{status: filters.status, participation: filters.participation}}
                onApply={changeFilters}
                renderFilters={(draft, change) => (
                    <>
                        <FilterField
                            label={t("projects.status")}
                            allLabel={t("projects.allStatuses")}
                            value={draft.status}
                            onChange={(status) => change({status})}
                            options={PROJECT_STATUSES.map((value) => ({value, label: t(`projects.statuses.${value}`)}))}
                        />
                        <FilterField
                            label={t("projects.participation")}
                            allLabel={t("projects.allProjects")}
                            value={draft.participation}
                            onChange={(participation) => change({participation})}
                            options={[{value: "joined", label: t("projects.joinedOnly")}]}
                        />
                    </>
                )}
                isFiltered={Boolean(filters.status || filters.participation)}
                onClear={() => changeFilters(NO_FILTERS)}
                count={projects && t("projects.count", {count: matches.length})}
            />

            <div className={styles.table}>
                <PagingTable
                    totalPages={Math.ceil(matches.length / PAGE_SIZE)}
                    isLoading={isLoading}
                    page={page}
                    onPageChange={setPage}
                >
                    <thead>
                        <tr>
                            <th className={styles.wide}>{t("projects.name")}</th>
                            <th>{t("projects.status")}</th>
                            <th>{t("projects.progress")}</th>
                            <th>{t("projects.dueDate")}</th>
                            <th>{t("projects.owner")}</th>
                            <th>{t("projects.participants")}</th>
                        </tr>
                    </thead>
                    <tbody>
                        {visible.length === 0 && !isLoading && (
                            <tr>
                                <td colSpan={6} className={styles.empty} role={errorMessage ? "alert" : undefined}>
                                    {errorMessage ?? t("projects.empty")}
                                </td>
                            </tr>
                        )}
                        {visible.map((project) => (
                            <tr key={project.id}>
                                <td>
                                    <Link to={`/projects/${project.id}`} className={styles.name} title={project.name}>
                                        {project.name}
                                    </Link>
                                </td>
                                <td><ProjectStatusBadge status={project.status}/></td>
                                <td><ProjectProgress progress={project.progress}/></td>
                                <td>
                                    {project.dueDate ? formatProjectDate(project.dueDate, locale) : t("common.notSet")}{" "}
                                    {isOverdue(project) && <Badge variant="danger">{t("projects.overdue")}</Badge>}
                                </td>
                                <td>{project.owner ? <UserInfo user={project.owner}/> : t("common.notSet")}</td>
                                <td><Participants project={project}/></td>
                            </tr>
                        ))}
                    </tbody>
                </PagingTable>
            </div>

            {isCreating && (
                <CreateModal
                    onClose={() => setIsCreating(false)}
                    onCreate={(project) => navigate(`/projects/${project.id}`)}
                />
            )}
        </Page>
    );
}

/** 立ち上げユーザーを含む参加者のアイコンと人数 */
function Participants({project}) {
    const {t} = useI18n();
    const people = [project.owner, ...project.members.map(({user}) => user)].filter(Boolean);

    return (
        <div className={styles.participants} title={people.map(({displayName}) => displayName).join(", ")}>
            <div className={styles.avatars} aria-hidden="true">
                {people.slice(0, MAX_AVATARS).map((person) => (
                    <Avatar key={person.id} url={person.avatarUrl} className={styles.avatar}>
                        {person.displayName.charAt(0).toUpperCase()}
                    </Avatar>
                ))}
            </div>
            {t("projects.participantCount", {count: people.length})}
        </div>
    );
}
