package edu.sc.seis.TauP.cmdline;

import edu.sc.seis.TauP.*;
import edu.sc.seis.TauP.cmdline.args.FindExcludeArgs;
import picocli.CommandLine;

import java.io.IOException;
import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;

import static edu.sc.seis.TauP.cmdline.TauP_Tool.OPTIONS_HEADING;

@CommandLine.Command(name = "walk",
        description = "Walk seismic phases in an earth model.",
        defaultValueProvider = TauPConfiguration.class,
        optionListHeading = OPTIONS_HEADING,
        usageHelpAutoWidth = true)
public class TauP_Walk extends TauP_PhaseDescribe {

    @Override
    public void start() throws IOException, TauPException {
        PrintWriter writer = outputTypeArgs.createWriter(spec.commandLine().getOut());
        String colDelim = " ";

        if (getSourceDepths().size() > 1) {
            throw new TauPException("At most one sourcedepth can be given to walk: "+getSourceDepths().size());
        }
        Double sourceDepth = 0.0;
        if (!getSourceDepths().isEmpty()) {
            sourceDepth = getSourceDepths().get(0);
        }

        TauModel tMod = modelArgs.depthCorrected(sourceDepth);

        Double recDepth = 0.0;
        if (!getReceiverDepths().isEmpty()) {
            recDepth = getReceiverDepths().get(0);
        }
        TauModel tModRecDepth = tMod.splitBranch(recDepth);
        List<Double> excludeDepths = findExcludeArgs.getExcludedDepths(tModRecDepth);
        List<Double> actualExcludeDepths = findExcludeArgs.matchDepthToDiscon(excludeDepths, tMod.getVelocityModel(), findExcludeArgs.excludeDepthTol);

        SeismicPhaseWalk walker = new SeismicPhaseWalk(tModRecDepth,
                null, null,
                tMod.findBranch(recDepth));
        if (findExcludeArgs.onlyPWave) {
            walker.setAllowSWave(false);
        } else if (findExcludeArgs.onlySWave) {
            walker.setAllowPWave(false);
        }
        walker.excludeBoundaries(actualExcludeDepths);

        List<ProtoSeismicPhase> protoList = new ArrayList();
        boolean allowPWave = ! findExcludeArgs.onlySWave;
        boolean allowSWave = ! findExcludeArgs.onlyPWave;
        if ( allowPWave ) {
            protoList.addAll(walker.createSourceSegments(tModRecDepth, true, recDepth));
        }
        if ( allowSWave) {
            protoList.addAll(walker.createSourceSegments(tModRecDepth, false, recDepth));
        }

        Scanner scanner = new Scanner(System.in);
        ProtoSeismicPhase prevProto = null;
        while (true) {
            writer.println();
            if (prevProto==null) {
                writer.println("Start...");
            } else {
                ProtoSeismicPhase cons = walker.consolidateSegment(prevProto);
                writer.println("current: ");
                writer.println("   "+cons.getPuristName()+" "+cons.branchNumSeqStrWithSegBreaks()+" -> "+cons.getEndAction()+" at "+cons.endSegment().getEndDepth());
            }

            if (protoList.isEmpty()) {
                writer.println("All options FAIL, choose 'b' to go back a step.");
                if (TauPConfig.DEBUG && prevProto!=null) {
                    List<ProtoSeismicPhase> nextLegs = walker.nextLegs(prevProto.gettMod(), prevProto, allowPWave, allowSWave);
                    List<SeismicPhase> nextPhases = new ArrayList<>();
                    for (ProtoSeismicPhase p : nextLegs) {
                        nextPhases.add(p.asSeismicPhase());
                    }
                    printResultText(writer, nextPhases);
                }
            } else {
                List<List<String>> allLines = new ArrayList<>();
                List<String> headerLine = new ArrayList<>();
                headerLine.addAll(List.of("Index", "", "Type", "Action", "", "Depth", "Name", "Description", "Min p s/deg", "Max p"));
                allLines.add(headerLine);
                for (int i = 0; i < protoList.size(); i++) {
                    ProtoSeismicPhase p = walker.consolidateSegment(protoList.get(i));
                    if (!p.isSuccessful()) {
                        // failure is not an option
                        continue;
                    }
                    List<String> line = new ArrayList<>();
                    allLines.add(line);
                    String article = "at";
                    if (p.endSegment().getEndAction() == PhaseInteraction.TURN) {
                        article = "above";
                    }
                    String pOrS = p.endSegment().getIsPWave() ? "P" : "S";
                    line.add("" + i);
                    line.add(" -> ");
                    line.add(pOrS);
                    line.add(p.getEndAction().name());
                    line.add(article);
                    line.add(Outputs.formatDepth(p.endSegment().getEndDepth()));
                    line.add(p.getPuristName());
                    line.add(p.branchNumSeqStrWithSegBreaks());
                    line.add(Outputs.formatRayParam(p.endSegment().getMinRayParamDeg()));
                    line.add(Outputs.formatRayParam(p.endSegment().getMaxRayParamDeg()));
                }
                Outputs.alignColumns(allLines);

                String hline = String.join(colDelim, allLines.get(0));
                writer.println(hline);
                StringBuilder dashes = new StringBuilder();
                dashes.append("-".repeat(hline.length()));
                writer.println(dashes);
                for (List<String> line : allLines.subList(1, allLines.size())) {
                    writer.println(String.join(colDelim, line));
                }
            }
            String nextCmd = scanner.next();
            if (nextCmd.startsWith("q")) {
                break;
            } else if (nextCmd.startsWith("?")) {
                printHelp(writer);
                continue;
            } else if (nextCmd.equals("b")) {
                if (prevProto != null) {
                    prevProto = new ProtoSeismicPhase(prevProto.getSegmentList().subList(0, prevProto.getSegmentList().size() - 1),
                            recDepth);
                    protoList = attemptNext(walker, prevProto, allowPWave, allowSWave);
                }
                continue;
            }
            try {
                int choice = Integer.parseInt(nextCmd.trim());
                prevProto = protoList.get(choice);
                if (prevProto.isSuccessful() && (prevProto.getEndAction() != PhaseInteraction.END && prevProto.getEndAction() != PhaseInteraction.END_DOWN)) {
                    protoList = attemptNext(walker, prevProto, allowPWave, allowSWave);
                } else {
                    // END or FAIL
                    ProtoSeismicPhase cons = walker.consolidateSegment(prevProto);
                    writer.println();
                    writer.println("Phase: "+cons.getPuristName());

                    clearPhases();
                    phaseArgs.setPhaseNames(List.of(cons.getPuristName()));
                    printResultText(writer, getSeismicPhases());
                    break;
                }
            } catch (NumberFormatException e) {
                throw new RuntimeException(e);
            }
        }

        writer.close();
    }

    List<ProtoSeismicPhase> attemptNext(SeismicPhaseWalk walker,
                                        ProtoSeismicPhase prevProto,
                                        boolean allowPWave, boolean allowSWave) throws TauModelException {
        List<ProtoSeismicPhase> nextLegs = walker.nextLegs(prevProto.gettMod(), prevProto, allowPWave, allowSWave);
        List<ProtoSeismicPhase> protoList = new ArrayList<>();
        for (ProtoSeismicPhase next : nextLegs) {
            if (next.isSuccessful()) {
                protoList.add(next);
            }
        }
        return protoList;
    }

    public void printHelp(PrintWriter writer) {
        writer.println("? to print help");
        writer.println("b to back up one step");
        writer.println("number to follow that path");
        writer.println("q to quit");
    }

    @CommandLine.Mixin
    FindExcludeArgs findExcludeArgs = new FindExcludeArgs();

}
