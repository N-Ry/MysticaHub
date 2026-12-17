import {useMemo} from "react";
import {Background, Controls, MarkerType, ReactFlow} from "@xyflow/react";
import "@xyflow/react/dist/style.css";
import {useI18n} from "../../../../../../i18n/index.js";
import {getConnectionProblem} from "../../../../../../utils/roadmap.js";
import {useTheme} from "../../../../../../utils/theme.js";
import RoadmapNode from "../RoadmapNode/RoadmapNode.jsx";
import styles from "./RoadmapCanvas.module.css";

const NODE_COMPONENTS = {roadmap: RoadmapNode};
const FIT_PADDING = 0.2;

/**
 * ロードマップのグラフ。保存は行わず、操作を親に伝えるだけにする。
 * fitMaxZoom は、全体を表示するときの拡大率の上限。
 * グラフの中では ID を文字列で扱うため、親には数値に戻して渡す。
 */
export default function RoadmapCanvas({
                                          flowNodes, roadmap, selectedId, fitMaxZoom = 1, onNodesChange, onSelect, onConnect, onReject,
                                          onInit,
                                      }) {
    const {t} = useI18n();
    const {resolvedTheme} = useTheme();
    const {nodes, edges, canEdit} = roadmap;

    const fitViewOptions = {maxZoom: fitMaxZoom, padding: FIT_PADDING};

    // 選択は、詳細を表示している項目に揃える
    const selectableNodes = useMemo(
        () => flowNodes.map((node) => ({...node, selected: node.id === String(selectedId)})),
        [flowNodes, selectedId],
    );

    const flowEdges = useMemo(() => {
        const doneIds = new Set(nodes.filter(({status}) => status === "DONE").map(({id}) => id));

        return edges.map(({id, sourceId, targetId, inputId}) => {
            const color = doneIds.has(sourceId) ? "var(--primary)" : "var(--text-muted)";
            return {
                id: String(id),
                source: String(sourceId),
                target: String(targetId),
                targetHandle: inputId === null ? null : String(inputId),
                style: {stroke: color, strokeWidth: 2},
                markerEnd: {type: MarkerType.ArrowClosed, color},
            };
        });
    }, [nodes, edges]);

    const handleNodesChange = (changes) => {
        const selections = changes.getByType("select");
        const added = selections.find(({selected}) => selected);

        if (added) {
            onSelect(Number(added.id));
        } else if (selections.some(({id}) => id === String(selectedId))) {
            onSelect(null);
        }
        onNodesChange(changes);
    };

    const toInputId = (handleId) => handleId ? Number(handleId) : null;

    const getProblem = ({source, target, targetHandle}) =>
        getConnectionProblem(roadmap, Number(source), Number(target), toInputId(targetHandle));

    // つなげない線は、離しても何も起きないように見えるため、理由を伝える
    const handleConnectEnd = (event, {isValid, fromNode, toNode, fromHandle, toHandle}) => {
        if (isValid !== false || !toNode || !toHandle || fromNode.id === toNode.id || fromHandle.type === toHandle.type) return;

        // 左の端子から引いたときは、始点が後の項目になる
        const [source, target, targetHandle] = fromHandle.type === "source"
            ? [fromNode, toNode, toHandle] : [toNode, fromNode, fromHandle];
        const problem = getProblem({source: source.id, target: target.id, targetHandle: targetHandle.id});
        if (problem) onReject(problem);
    };

    return (
        <ReactFlow
            className={`${resolvedTheme} ${styles.canvas}`}
            aria-label={t("roadmap.canvas")}
            nodeTypes={NODE_COMPONENTS}
            nodes={selectableNodes}
            edges={flowEdges}
            onNodesChange={handleNodesChange}
            onConnect={({source, target, targetHandle}) =>
                onConnect(Number(source), Number(target), toInputId(targetHandle))}
            onConnectEnd={handleConnectEnd}
            isValidConnection={(connection) => getProblem(connection) === null}
            onInit={onInit}
            nodesDraggable={canEdit}
            nodesConnectable={canEdit}
            selectNodesOnDrag={false}
            edgesFocusable={false}
            // 削除は確認してから行う。また、選べる項目は 1 つだけにする
            deleteKeyCode={null}
            selectionKeyCode={null}
            multiSelectionKeyCode={null}
            fitView
            fitViewOptions={fitViewOptions}
            minZoom={0.2}
            ariaLabelConfig={{
                "node.a11yDescription.default": t("roadmap.nodeHelpMove"),
                "node.a11yDescription.keyboardDisabled": t("roadmap.nodeHelp"),
                "controls.ariaLabel": t("roadmap.canvas"),
                "controls.zoomIn.ariaLabel": t("roadmap.zoomIn"),
                "controls.zoomOut.ariaLabel": t("roadmap.zoomOut"),
                "controls.fitView.ariaLabel": t("roadmap.fitView"),
            }}
        >
            <Background gap={24}/>
            <Controls showInteractive={false} fitViewOptions={fitViewOptions}/>
        </ReactFlow>
    );
}
