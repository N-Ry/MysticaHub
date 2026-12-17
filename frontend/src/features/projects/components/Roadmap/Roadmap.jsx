import {useCallback, useEffect, useRef, useState} from "react";
import {createPortal} from "react-dom";
import {useLocation} from "react-router-dom";
import {
    addDeliverable, addEdge, addNode, changeNodeStatus, deleteEdge, deleteNode, getRoadmap, moveNodes,
    removeDeliverable, reopenTask, reviewTask, runScript, setCompletionNode, submitTask, updateNode, withdrawTask,
} from "../../../../api/roadmapApi.js";
import {Button, CloseButton} from "../../../../components/common/Buttons/Buttons.jsx";
import Card from "../../../../components/common/Card/Card.jsx";
import {ConfirmationModal, ExclamationModal, Modal} from "../../../../components/common/Modal/Modals.jsx";
import {useError} from "../../../../context/ErrorContext.jsx";
import {useSuccess} from "../../../../context/SuccessContext.jsx";
import {useI18n} from "../../../../i18n/index.js";
import {getFriendlyErrorMessage} from "../../../../utils/errorHandler.js";
import {getProgress, NODE_TYPE_ICON} from "../../../../utils/roadmap.js";
import {useMediaQuery} from "../../../../utils/useMediaQuery.js";
import DeliverableModal from "./components/DeliverableModal/DeliverableModal.jsx";
import NodeDetails from "./components/NodeDetails/NodeDetails.jsx";
import NodeList from "./components/NodeList/NodeList.jsx";
import NodeModal from "./components/NodeModal/NodeModal.jsx";
import RoadmapCanvas from "./components/RoadmapCanvas/RoadmapCanvas.jsx";
import ReturnModal from "./components/ReturnModal/ReturnModal.jsx";
import styles from "./Roadmap.module.css";

const MOVE_SAVE_DELAY_MS = 400; // 矢印キーでの移動を、1 回ずつ保存しないようにする
const NODE_GAP = 280; // 追加した項目を、選んでいる項目の右に並べる間隔

/** 測定済みの大きさを引き継ぎ、読み込み直すたびに線がちらつかないようにする */
const toFlowNodes = ({nodes, completionNodeId}, current) => {
    const known = new Map(current.map((node) => [node.id, node]));

    return nodes.map((node) => ({
        ...known.get(String(node.id)),
        id: String(node.id),
        type: "roadmap",
        position: {x: node.x, y: node.y},
        data: {node, isCompletion: node.id === completionNodeId},
        ariaLabel: node.title,
    }));
};

/**
 * ロードマップの表示と編集。親の高さいっぱいに広がり、選んだ項目の詳細は detailsContainer に表示する（狭い画面ではモーダル）。
 * participantsVersion が変わると読み込み直す。onStale は、参加者を含むプロジェクトが古くなったおそれがあるときに、
 * onProgress は、変更した後のタスクの進み具合を伝えるときに呼ぶ
 */
export default function Roadmap({project, participantsVersion, detailsContainer, onStale, onProgress}) {
    const {t, tRich} = useI18n();
    const {showError} = useError();
    const {showSuccess} = useSuccess();
    const isNarrow = useMediaQuery("(max-width: 768px)");
    const [roadmap, setRoadmap] = useState(null);
    const [flowNodes, setFlowNodes] = useState([]);
    const [errorMessage, setErrorMessage] = useState(null);
    const {key: locationKey, search} = useLocation();
    const requestedId = Number(new URLSearchParams(search).get("node")) || null;
    const [handledKey, setHandledKey] = useState(locationKey);
    const [selectedId, setSelectedId] = useState(requestedId);
    const [isExpanded, setIsExpanded] = useState(false); // モーダルで大きく表示している
    const [modal, setModal] = useState(null); // {node}。追加では node が無い
    const [taskDialog, setTaskDialog] = useState(null); // {type: "deliverable" | "return" | "reopen" | "completion", node}
    const [deleteTarget, setDeleteTarget] = useState(null);
    const [isSubmitting, setIsSubmitting] = useState(false);
    const canvasRef = useRef(null);
    const flowRef = useRef(null);
    const moves = useRef(new Map()); // まだ保存していない移動
    const moveTimer = useRef(null);

    // 開いている間に、通知などから別の項目へ移動してきた。閉じた後に同じ項目を開き直せるよう、移動ごとに判定する
    if (locationKey !== handledKey) {
        setHandledKey(locationKey);
        if (requestedId) setSelectedId(requestedId);
    }

    const applyRoadmap = useCallback((data) => {
        setRoadmap(data);
        setFlowNodes((current) => toFlowNodes(data, current));
    }, []);

    const saveMoves = useCallback(async () => {
        clearTimeout(moveTimer.current);
        if (moves.current.size === 0) return;

        const positions = [...moves.current].map(([id, {x, y}]) => ({id, x, y}));
        moves.current.clear();
        try {
            await moveNodes(project.id, positions);
        } catch (error) {
            showError(getFriendlyErrorMessage(error));
        }
    }, [project.id, showError]);

    useEffect(() => {
        let ignore = false;

        saveMoves() // 読み込んだ位置で、動かしたばかりの項目を戻さない
            .then(() => getRoadmap(project.id))
            .then((data) => {
                if (!ignore) applyRoadmap(data);
            })
            .catch((error) => {
                if (!ignore) setErrorMessage(getFriendlyErrorMessage(error));
            });

        return () => {
            ignore = true;
        };
        // locationKey: 通知から来たときに、開いたままの古い内容を見せない
    }, [project.id, locationKey, participantsVersion, applyRoadmap, saveMoves]);

    // 移動した直後に画面を離れても、保存する
    useEffect(() => () => {
        saveMoves();
    }, [saveMoves]);

    const handleNodesChange = (changes) => {
        setFlowNodes((current) => changes.applyTo(current));

        const finished = changes.getByType("position").filter(({dragging, position}) => !dragging && position);
        if (finished.length === 0) return;

        finished.forEach(({id, position}) => moves.current.set(Number(id), position));
        clearTimeout(moveTimer.current);
        moveTimer.current = setTimeout(saveMoves, MOVE_SAVE_DELAY_MS);
    };

    const reload = async () => {
        try {
            applyRoadmap(await getRoadmap(project.id));
        } catch (error) {
            console.error(error);
        }
    };

    /** 変更を送り、返ってきた全体を表示する。失敗したら null を返す */
    const submit = async (request, message) => {
        setIsSubmitting(true);
        try {
            await saveMoves(); // 返ってくる位置が古くならないよう、先に保存する
            const data = await request();
            applyRoadmap(data);
            onProgress(getProgress(data.nodes));
            if (message) showSuccess(message);
            if (data.projectStatus !== project.status) {
                const completionNode = data.nodes.find(({id}) => id === data.completionNodeId);
                const isDone = completionNode?.status === "DONE";
                if (isDone && data.projectStatus === "COMPLETED") {
                    showSuccess(t("roadmap.projectCompleted", {name: completionNode.title}));
                }
                if (completionNode && !isDone && project.status === "COMPLETED") showSuccess(t("roadmap.projectReopened"));
                await onStale(); // 画面のプロジェクトの状態も新しくする
            }
            return data;
        } catch (error) {
            // ほかの人が先に変更したか、削除した
            if (error.status === 409 || error.status === 404) {
                await Promise.all([reload(), onStale()]);
                // 開いたままでは、古い内容をもとに何度も保存しようとしてしまう
                setModal(null);
                setTaskDialog(null);
                showError(t("roadmap.conflict"));
            } else {
                showError(getFriendlyErrorMessage(error));
            }
            return null;
        } finally {
            setIsSubmitting(false);
        }
    };

    const getNewPosition = () => {
        const selected = flowNodes.find(({id}) => id === String(selectedId));
        let position;
        if (selected) {
            position = {x: selected.position.x + NODE_GAP, y: selected.position.y};
        } else if (flowRef.current && canvasRef.current) {
            const {left, top, width, height} = canvasRef.current.getBoundingClientRect();
            position = flowRef.current.screenToFlowPosition({x: left + width / 2 - 110, y: top + height / 2 - 50});
        } else {
            position = {x: 0, y: 0};
        }

        // ほかの項目にぴったり重なると、下にあることに気づけない
        while (flowNodes.some((node) =>
            Math.abs(node.position.x - position.x) < 40 && Math.abs(node.position.y - position.y) < 40
        )) {
            position = {x: position.x, y: position.y + 140};
        }
        return position;
    };

    const handleSave = async (values) => {
        const {node} = modal;
        const data = await (node
            ? submit(() => updateNode(project.id, node.id, values, node.version))
            : submit(() => addNode(project.id, values, getNewPosition()), t("roadmap.created", {name: values.title})));
        if (!data) return;

        if (node) {
            // 条件を変えると、合わなくなった線はバックエンドで外れる
            const keptIds = new Set(data.edges.map(({id}) => id));
            const isRemoved = roadmap.edges.some(({id, sourceId, targetId}) =>
                !keptIds.has(id) && (sourceId === node.id || targetId === node.id));
            showSuccess(t(isRemoved ? "roadmap.linksRemoved" : "roadmap.updated"));
        }
        setModal(null);
        if (!node) setSelectedId(Math.max(...data.nodes.map(({id}) => id)));
    };

    const handleDelete = async () => {
        const data = await submit(
            () => deleteNode(project.id, deleteTarget.id),
            t("roadmap.deleted", {name: deleteTarget.title}),
        );
        setDeleteTarget(null);
        if (data) setSelectedId(null);
    };

    const handleChangeStatus = (node, status) => submit(
        () => changeNodeStatus(project.id, node.id, status),
        t("roadmap.statusChanged", {name: node.title, status: t(`roadmap.statuses.${node.type}.${status}`)}),
    );

    const handleRunScript = async (node) => {
        const data = await submit(() => runScript(project.id, node.id));
        if (!data) return;

        if (data.nodes.find(({id}) => id === node.id)?.script.failed) {
            showError(t("roadmap.scriptError", {name: node.title}));
        } else if (data.projectStatus === project.status) {
            showSuccess(t("roadmap.scriptFinished", {name: node.title}));
        }
    };

    const taskHandlers = {
        onSubmit: (node) => submit(
            () => submitTask(project.id, node.id), t("roadmap.submitted", {name: node.title})),
        onWithdraw: (node) => submit(
            () => withdrawTask(project.id, node.id), t("roadmap.withdrawn", {name: node.title})),
        onApprove: (node) => submit(
            () => reviewTask(project.id, node, {approved: true}), t("roadmap.approved", {name: node.title})),
        onReturn: (node) => setTaskDialog({type: "return", node}),
        onReopen: (node) => setTaskDialog({type: "reopen", node}),
    };

    const handleReturn = async (comment) => {
        const {node} = taskDialog;
        const data = await submit(
            () => reviewTask(project.id, node, {approved: false, comment}),
            t("roadmap.returned", {name: node.title}),
        );
        if (data) setTaskDialog(null);
    };

    const handleReopen = async () => {
        const {node} = taskDialog;
        await submit(() => reopenTask(project.id, node.id), t("roadmap.reopened", {name: node.title}));
        setTaskDialog(null);
    };

    const handleSetCompletion = async () => {
        const {node} = taskDialog;
        const data = await submit(
            () => setCompletionNode(project.id, node.id), t("roadmap.completionSet", {name: node.title}));
        setTaskDialog(null);
        if (data) await onStale(); // プロジェクトの version が変わる
    };

    const handleClearCompletion = async () => {
        const data = await submit(() => setCompletionNode(project.id, null), t("roadmap.completionCleared"));
        if (data) await onStale();
    };

    const handleConnect = (sourceId, targetId, inputId) =>
        submit(() => addEdge(project.id, sourceId, targetId, inputId));

    if (!roadmap) {
        return (
            <Card fill>
                <p className={styles.message} role={errorMessage ? "alert" : "status"}>
                    {errorMessage ?? t("common.loading")}
                </p>
            </Card>
        );
    }

    const canEdit = roadmap.canEdit && !isNarrow;
    const isEmpty = roadmap.nodes.length === 0;
    const selectedNode = roadmap.nodes.find(({id}) => id === selectedId);
    const details = selectedNode && (
        <NodeDetails
            node={selectedNode}
            roadmap={roadmap}
            canEdit={canEdit}
            isSubmitting={isSubmitting}
            onChangeStatus={handleChangeStatus}
            onRunScript={handleRunScript}
            taskHandlers={taskHandlers}
            onAddDeliverable={(node) => setTaskDialog({type: "deliverable", node})}
            onRemoveDeliverable={(node, deliverable) => submit(
                () => removeDeliverable(project.id, node.id, deliverable.id), t("roadmap.deliverableRemoved"))}
            onConnect={handleConnect}
            onDisconnect={(edgeId) => submit(() => deleteEdge(project.id, edgeId))}
            onSetCompletion={(node, isCompletion) => isCompletion
                ? setTaskDialog({type: "completion", node}) : handleClearCompletion()}
            onEdit={(node) => setModal({node})}
            onDelete={setDeleteTarget}
        />
    );

    const hasCanvas = !isNarrow && (canEdit || !isEmpty);
    const canvas = (
        <>
            <div className={styles.toolbar}>
                {canEdit && <p>{t("roadmap.hint")}</p>}
                <div className={styles.toolbarActions}>
                    {!isExpanded && (
                        <Button variant="secondary" size="sm" onClick={() => setIsExpanded(true)}>
                            <i className="bi bi-arrows-fullscreen"></i> {t("roadmap.expand")}
                        </Button>
                    )}
                    {canEdit && (
                        <Button size="sm" onClick={() => setModal({})}>
                            <i className="bi bi-plus-lg"></i> {t("roadmap.add")}
                        </Button>
                    )}
                </div>
            </div>
            <div className={styles.workspace} ref={canvasRef}>
                <RoadmapCanvas
                    flowNodes={flowNodes}
                    roadmap={roadmap}
                    selectedId={selectedId}
                    fitMaxZoom={isExpanded ? 1.5 : 1}
                    onNodesChange={handleNodesChange}
                    onSelect={setSelectedId}
                    onConnect={handleConnect}
                    onReject={(messageKey) => showError(t(messageKey))}
                    onInit={(instance) => {
                        flowRef.current = instance;
                    }}
                />
                {isEmpty && <p className={styles.empty}>{t("roadmap.empty")}</p>}
            </div>
        </>
    );
    const detailsPanel = !isNarrow && selectedNode && (
        <aside className={styles.details} aria-label={selectedNode.title}>
            {/* 別の項目を選んだら、先頭から表示する */}
            <Card
                key={selectedNode.id}
                title={<span className={styles.detailsTitle}>{selectedNode.title}</span>}
                mutedHeader
                fill
                bodyClassName={styles.detailsBody}
                actions={<CloseButton onClick={() => setSelectedId(null)}/>}
            >
                {details}
            </Card>
        </aside>
    );

    return (
        <div className={styles.roadmap}>
            {isNarrow && roadmap.canEdit && <div className={styles.toolbar}><p>{t("roadmap.mobileHint")}</p></div>}

            {isEmpty && (isNarrow || !canEdit) && (
                <Card><p className={styles.message}>{t("roadmap.emptyReadOnly")}</p></Card>
            )}

            {isNarrow && !isEmpty && (
                <NodeList
                    nodes={roadmap.nodes}
                    completionNodeId={roadmap.completionNodeId}
                    onSelect={setSelectedId}
                />
            )}

            {isNarrow && (
                <Modal
                    isOpen={Boolean(selectedNode)}
                    title={selectedNode?.title}
                    icon={NODE_TYPE_ICON[selectedNode?.type]}
                    onClose={() => setSelectedId(null)}
                >
                    {details}
                </Modal>
            )}

            {/* グラフは 1 つだけ表示し、拡大中はモーダルの中へ移す */}
            {hasCanvas && (isExpanded ? <div className={styles.workspace}></div> : canvas)}

            {hasCanvas && isExpanded && (
                <Modal
                    isOpen
                    title={`${project.name} - ${t("roadmap.title")}`}
                    icon="bi-diagram-3"
                    size="full"
                    padded={false}
                    onClose={() => setIsExpanded(false)}
                >
                    <div className={styles.expanded}>
                        <div className={styles.expandedCanvas}>{canvas}</div>
                        {detailsPanel}
                    </div>
                </Modal>
            )}

            {!isExpanded && detailsPanel && detailsContainer && createPortal(detailsPanel, detailsContainer)}

            {modal && (
                <NodeModal
                    node={modal.node}
                    project={project}
                    isSubmitting={isSubmitting}
                    onSubmit={handleSave}
                    onClose={() => setModal(null)}
                />
            )}

            {/* 追加した結果を表に出せるよう、開いたときの node ではなく最新の内容を渡す */}
            {taskDialog?.type === "deliverable" && selectedNode && (
                <DeliverableModal
                    node={selectedNode}
                    project={project}
                    isSubmitting={isSubmitting}
                    onAdd={(node, file) => submit(
                        () => addDeliverable(project.id, node.id, file.id),
                        t("roadmap.deliverableAdded", {name: file.name}),
                    )}
                    onClose={() => setTaskDialog(null)}
                />
            )}

            {taskDialog?.type === "return" && (
                <ReturnModal
                    isSubmitting={isSubmitting}
                    onSubmit={handleReturn}
                    onClose={() => setTaskDialog(null)}
                />
            )}

            <ConfirmationModal
                title={t("roadmap.reopen")}
                isOpen={taskDialog?.type === "reopen"}
                confirmDisabled={isSubmitting}
                confirmButtonText={t("roadmap.reopen")}
                onConfirm={handleReopen}
                onCancel={() => setTaskDialog(null)}
                size="sm"
            >
                <p>{tRich("roadmap.reopenConfirm", {name: <strong key="name">{taskDialog?.node.title}</strong>})}</p>
                <p>{t("roadmap.reopenNote")}</p>
            </ConfirmationModal>

            <ConfirmationModal
                title={t("roadmap.setCompletion")}
                isOpen={taskDialog?.type === "completion"}
                confirmDisabled={isSubmitting}
                confirmButtonText={t("roadmap.setCompletion")}
                onConfirm={handleSetCompletion}
                onCancel={() => setTaskDialog(null)}
                size="sm"
            >
                <p>{tRich("roadmap.setCompletionConfirm", {
                    name: <strong key="name">{taskDialog?.node.title}</strong>,
                })}</p>
                <p>{t("roadmap.setCompletionNote")}</p>
            </ConfirmationModal>

            <ExclamationModal
                title={t("common.delete")}
                isOpen={deleteTarget !== null}
                confirmDisabled={isSubmitting}
                onConfirm={handleDelete}
                onCancel={() => setDeleteTarget(null)}
                size="sm"
            >
                <p>{tRich("roadmap.deleteConfirm", {name: <strong key="name">{deleteTarget?.title}</strong>})}</p>
                <p>{t("roadmap.deleteNote")}</p>
            </ExclamationModal>
        </div>
    );
}
