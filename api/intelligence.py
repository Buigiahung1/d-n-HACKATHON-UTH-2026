"""A bounded projection of the current role's verified SQLite vault snapshot.

Each edge counts distinct incident rows, not people or independent campaigns.
Projection is disposable: no raw text, IDs, separate graph store or stale edges.
"""
from api.campaign import SIGNALS

VISIBLE=frozenset(SIGNALS) | {"LINK_UNVERIFIED","OTP_REQUEST","CALLBACK_MISMATCH"}


def summarize(rows):
    import networkx as nx

    graph=nx.Graph()
    indicators=set()
    incidents=set()
    for row in rows[:100]:
        if row["status"] not in ("OPEN","RESOLVED"):
            continue
        case=("case",row["id"])
        if case in incidents:
            continue
        incidents.add(case)
        codes=VISIBLE.intersection(row["codes"].split(","))
        indicators.update(codes)
        graph.add_edges_from((case,code) for code in codes)
    projected=nx.bipartite.weighted_projected_graph(graph,sorted(indicators)) if indicators else nx.Graph()
    links=[]
    for u,v,n in projected.edges(data="weight"):
        if n>=2:
            left,right=sorted((u,v))
            links.append(dict(left=left,right=right,support=n))
    links.sort(key=lambda x:(-x["support"],x["left"],x["right"]))
    return dict(incidents=len(incidents),links=links[:12],totalLinks=len(links),
                minimumSupport=2,scope="recent_non_dismissed_incidents")
