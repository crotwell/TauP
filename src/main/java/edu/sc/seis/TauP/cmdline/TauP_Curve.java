package edu.sc.seis.TauP.cmdline;

import com.google.gson.GsonBuilder;
import edu.sc.seis.TauP.*;
import edu.sc.seis.TauP.cmdline.args.*;
import edu.sc.seis.TauP.gson.ArrivalSerializer;
import edu.sc.seis.TauP.gson.GsonUtil;
import edu.sc.seis.TauP.gson.ScatteredArrivalSerializer;
import picocli.CommandLine;

import java.io.IOException;
import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.List;

import static edu.sc.seis.TauP.SphericalCoords.RtoD;
import static edu.sc.seis.TauP.SphericalCoords.TWOPI;
import static edu.sc.seis.TauP.XYPlottingData.trimAllToMinMax;
import static edu.sc.seis.TauP.cmdline.TauP_Tool.OPTIONS_HEADING;
import static edu.sc.seis.TauP.cmdline.args.ModelArgs.depthsToString;

@CommandLine.Command(name = "curve",
        description = "Plot travel time vs. distance and other curves for seismic phases.",
        defaultValueProvider = TauPConfiguration.class,
        optionListHeading = OPTIONS_HEADING,
        usageHelpAutoWidth = true)
public class TauP_Curve extends TauP_AbstractPhaseTool {
    public TauP_Curve() {
        super(new GraphicOutputTypeArgs(OutputTypes.TEXT, "taup_curve"));
        outputTypeArgs = (GraphicOutputTypeArgs)abstractOutputTypeArgs;
    }

    /**
     * preforms intialization of the tool. Properties are queried for the
     * default model to load, source depth to use, phases to use, etc.
     */
    public void init() throws TauPException {
        super.init();
    }

    @Override
    public void start() throws IOException, TauPException {
        PrintWriter writer = outputTypeArgs.createWriter(spec.commandLine().getOut());
        List<XYPlottingData> xy = calculate(xAxisType, yAxisType);
        if (xAxisMinMax.length == 2 || yAxisMinMax.length == 2) {
            xy = trimAllToMinMax(xy, xAxisMinMax, yAxisMinMax);
        }
        printResult(writer, xy);
        writer.close();
    }

    public List<XYPlottingData> calculate(AxisType xAxisType, AxisType yAxisType) throws TauPException {
        List<XYPlottingData>  xy = calculateLinear(xAxisType, yAxisType);
        if (isReduceTime()) {
            xy = reduce(xy);
        }
        if (isxAxisAbs() || isyAxisAbs()) {
            xy = XYPlotOutput.recalcForAbs(xy, isxAxisAbs(), isyAxisAbs());
        }
        if (isxAxisLog() || isyAxisLog()) {
            xy = XYPlotOutput.recalcForLog(xy, isxAxisLog(), isyAxisLog());
        }
        return xy;
    }

    public List<XYPlottingData> calculateLinear(AxisType xAxisType, AxisType yAxisType) throws TauPException {
        List<SeismicPhase> phaseList = getSeismicPhases();
        List<XYPlottingData> out = new ArrayList<>();
        for (SeismicPhase phase: phaseList) {
            String phaseDesc = xAxisType+"/"+yAxisType+" "+phase.getName()+" for a source depth of "+phase.getSourceDepth()+" kilometers in the "+phase.getTauModel().getModelName()+" model";
            String p_or_s = ColoringArgs.BOTH_PSWAVE;
            if (phase.isAllSWave()) {
                p_or_s = ColoringArgs.SWAVE;
            } else if (phase.isAllPWave()) {
                p_or_s = ColoringArgs.PWAVE;
            }
            boolean ensure180 = (xAxisType==AxisType.degree180 || yAxisType==AxisType.degree180
                    || xAxisType==AxisType.kilometer180 || yAxisType==AxisType.kilometer180
                    || xAxisType==AxisType.radian180 || yAxisType==AxisType.radian180);
            if(phase.hasArrivals()) {
                    SeismicPhase interpolatedPhase = phase.interpolatePhase(
                            Double.parseDouble(toolProps.getProperty("taup.curve.maxPathInc", "2")));
                    List<double[]> xData = calculatePlotForType(interpolatedPhase, xAxisType, ensure180);
                    List<double[]> yData = calculatePlotForType(interpolatedPhase, yAxisType, ensure180);
                    List<XYSegment> segments = XYSegment.createFromLists(xData, yData);
                    List<String> cssClasses = new ArrayList<>();
                    cssClasses.add(p_or_s);
                    cssClasses.add(SvgUtil.classForPhase(phase.getName()));
                    XYPlottingData xyp = new XYPlottingData(segments, xAxisType.name(), yAxisType.name(),
                            phase.getName(), phaseDesc, cssClasses);
                    xyp.cssClasses.add(p_or_s);
                    out.add(xyp);

                    if (phase.isAllSWave()) {
                        // second calc needed for sh, as psv done in main calc
                        if (xAxisType==AxisType.amp
                                    || yAxisType==AxisType.amp) {
                            AxisType xOther = xAxisType==AxisType.amp ? AxisType.ampsh : xAxisType;
                            AxisType yOther = yAxisType==AxisType.amp ? AxisType.ampsh : yAxisType;

                            xData = calculatePlotForType(interpolatedPhase, xOther, ensure180);
                            yData = calculatePlotForType(interpolatedPhase, yOther, ensure180);
                            List<XYSegment> sh_segments = XYSegment.createFromLists(xData, yData);
                            List<String> cssClassesCopy = new ArrayList<>(cssClasses);
                            cssClassesCopy.add("ampsh");
                            out.add(new XYPlottingData(sh_segments, xAxisType.name(), yAxisType.name(),
                                    "tr "+phase.getName(), phaseDesc, cssClassesCopy));
                        }
                        if (xAxisType==AxisType.radiation
                                || yAxisType==AxisType.radiation) {
                            AxisType xOther = xAxisType==AxisType.radiation ? AxisType.radiationsh : xAxisType;
                            AxisType yOther = yAxisType==AxisType.radiation ? AxisType.radiationsh : yAxisType;

                            xData = calculatePlotForType(interpolatedPhase, xOther, ensure180);
                            yData = calculatePlotForType(interpolatedPhase, yOther, ensure180);
                            List<XYSegment> sh_segments = XYSegment.createFromLists(xData, yData);
                            List<String> cssClassesCopy = new ArrayList<>(cssClasses);
                            cssClassesCopy.add("radiationsh");
                            out.add(new XYPlottingData(sh_segments, xAxisType.name(), yAxisType.name(),
                                    "tr "+phase.getName(), phaseDesc, cssClassesCopy));
                        }
                        // what about case of amp vs refltran, need 4 outputs?
                        if (xAxisType==AxisType.refltran
                                || yAxisType==AxisType.refltran) {
                            AxisType xOther = xAxisType==AxisType.refltran ? AxisType.refltransh : xAxisType;
                            AxisType yOther = yAxisType==AxisType.refltran ? AxisType.refltransh : yAxisType;

                            xData = calculatePlotForType(interpolatedPhase, xOther, ensure180);
                            yData = calculatePlotForType(interpolatedPhase, yOther, ensure180);
                            List<XYSegment> sh_segments = XYSegment.createFromLists(xData, yData);
                            List<String> cssClassesCopy = new ArrayList<>(cssClasses);
                            cssClassesCopy.add("refltransh");
                            out.add(new XYPlottingData(sh_segments, xAxisType.name(), yAxisType.name(),
                                    phase.getName(), phaseDesc, cssClassesCopy));
                        }
                    }

            }
        }
        return out;
    }

    public List<XYPlottingData> reduce(List<XYPlottingData> xy) throws TauModelException {
        List<XYPlottingData> out = new ArrayList<>();
        Double velFactor;
        if (axisIsDistanceLike(xAxisType) && axisIsTimeLike(yAxisType)) {
            // x is distance, y is time
            velFactor = reduceVelForAxis(xAxisType);
        } else if (axisIsDistanceLike(yAxisType) && axisIsTimeLike(xAxisType)) {
            velFactor = reduceVelForAxis(yAxisType);
        } else {
            throw new IllegalArgumentException("axis are not time and distance: "+xAxisType+" "+yAxisType);
        }
        if (velFactor == null || velFactor == 1.0 || velFactor == 0.0) {
            // either not set or nothing to do
            throw new IllegalArgumentException("Unable to reduce, red vel is invalid: "+velFactor);
            //return xy;
        }

        for (XYPlottingData xyp : xy) {
            List<XYSegment> redSeg = new ArrayList<>();
            for (XYSegment xyseg : xyp.segmentList) {
                double[] dist;
                double[] time;
                if (axisIsDistanceLike(xAxisType)) {
                    dist = xyseg.x;
                    time = xyseg.y;
                } else {
                    dist = xyseg.y;
                    time = xyseg.x;
                }
                for (int i = 0; i < dist.length; i++) {
                    time[i] = time[i] - dist[i] / velFactor;
                }
                if (axisIsDistanceLike(xAxisType)) {
                    redSeg.add(new XYSegment(dist, time));
                } else {
                    redSeg.add(new XYSegment(time, dist));
                }
            }
            XYPlottingData redxyp = new XYPlottingData(redSeg, xyp.xAxisType, xyp.yAxisType,
                    xyp.label, xyp.description+", reduce: "+getRedVelLabel(), xyp.cssClasses);
            out.add(redxyp);
        }
        return out;
    }

    public List<double[]> calculatePlotForType(SeismicPhase phase, AxisType axisType, boolean ensure180)
            throws SlownessModelException, TauModelException {
        if (phase instanceof CompositeSeismicPhase) {
            List<double[]> out = new ArrayList<>();
            for (SimpleContigSeismicPhase subphase : ((CompositeSeismicPhase) phase).getSubPhaseList()) {
                out.addAll(calculatePlotForTypeContig(subphase, axisType, ensure180));
            }
            return out;
        } else {
            return calculatePlotForTypeContig(phase, axisType, ensure180);
        }
    }

    protected List<double[]> calculatePlotForTypeContig(SeismicPhase phase, AxisType axisType, boolean ensure180)
            throws SlownessModelException, TauModelException {
        double[] out;
        boolean flatPhase = phase.getMaxRayParam() == phase.getMinRayParam();
        if (axisType==AxisType.radian || axisType==AxisType.radian180) {
            out = phase.getDist();
        } else if (axisType==AxisType.degree || axisType==AxisType.degree180) {
            out = phase.getDist();
            for (int i = 0; i < out.length; i++) {
                out[i] *= 180/Math.PI;
            }
        } else if (axisType==AxisType.kilometer || axisType==AxisType.kilometer180) {
            out = phase.getDist();
            double radToKm = getRadiusOfEarth();
            for (int i = 0; i < out.length; i++) {
                out[i] *= radToKm;
            }
        } else if (axisType==AxisType.rayparamrad) {
            out = phase.getRayParams();
        } else if (axisType==AxisType.rayparamdeg) {
            out = phase.getRayParams();
            for (int i = 0; i < out.length; i++) {
                out[i] /= RtoD;
            }
        } else if (axisType==AxisType.rayparamkm) {
            out = phase.getRayParams();
            double radToKm = getRadiusOfEarth();
            for (int i = 0; i < out.length; i++) {
                out[i] /= radToKm;
            }
        } else if (axisType==AxisType.time) {
            out = phase.getTime();
        } else if (axisType==AxisType.tau) {
            out = phase.getTau();
        } else if (axisType==AxisType.takeoffangle) {
            double[] dist = phase.getDist();
            out = new double[dist.length];
            for (int i = 0; i < dist.length; i++) {
                Arrival arrival = arrivalAtIndex(i, phase);
                out[i] = arrival.getTakeoffAngleDegree();
            }
        } else if (axisType==AxisType.incidentangle) {
            double[] dist = phase.getDist();
            out = new double[dist.length];
            for (int i = 0; i < dist.length; i++) {
                Arrival arrival = arrivalAtIndex(i, phase);
                out[i] = arrival.getIncidentAngleDegree();
            }
        } else if (axisType==AxisType.dincidentddeg || axisType==AxisType.dtakeoffddeg) {
            double[] dist = phase.getDist();
            out = new double[dist.length];
            Arrival prev = arrivalAtIndex(0, phase);
            double num;
            for (int i = 0; i < dist.length-1; i++) {
                Arrival arrival = arrivalAtIndex(i+1, phase);
                if (axisType == AxisType.dincidentddeg) {
                    num = arrival.getIncidentAngleDegree()-prev.getIncidentAngleDegree();
                } else {
                    num = arrival.getTakeoffAngleDegree()-prev.getTakeoffAngleDegree();
                }
                out[i] = (num)/(arrival.getDistDeg()-prev.getDistDeg());
                prev = arrival;
            }
            // last point use backwards, so same as -1
            out[out.length-1] = out[out.length-2];
        } else if (axisType==AxisType.maxdepth) {
            double[] dist = phase.getDist();
            out = new double[dist.length];
            for (int i = 0; i < dist.length; i++) {
                Arrival arrival = arrivalAtIndex(i, phase);
                out[i] = arrival.getDeepestPierce().getDepth();
            }
        } else if (axisType==AxisType.dpddelta || axisType==AxisType.dpddeg) {
            double[] dist = phase.getDist();
            out = new double[dist.length];
            for (int i = 0; i < dist.length; i++) {
                Arrival arrival = arrivalAtIndex(i, phase);
                if (axisType==AxisType.dpddelta) {
                    out[i] = arrival.getDRayParamDDelta();
                } else {
                    out[i] = arrival.getDRayParamDDeltaDeg();
                }
            }
        } else if (axisType==AxisType.radiation || axisType==AxisType.radiationpsv) {
            double[] dist = phase.getDist();
            out = new double[dist.length];
            for (int i = 0; i < dist.length; i++) {
                Arrival arrival = arrivalAtIndex(i, phase);
                out[i] = arrival.getRadiationPatternPSV();
            }
        } else if (axisType==AxisType.radiationsh) {
            double[] dist = phase.getDist();
            out = new double[dist.length];
            for (int i = 0; i < dist.length; i++) {
                Arrival arrival = arrivalAtIndex(i, phase);
                out[i] = arrival.getRadiationPatternSH();
            }
        } else if (axisType==AxisType.amp ||
                axisType==AxisType.amppsv ||
                axisType==AxisType.ampsh
        ) {
            boolean isAmpSH = axisType==AxisType.ampsh;
            double[] dist = phase.getDist();
            double[] amp = new double[dist.length];
            if (! isAmpSH || phase.isAllSWave()) {
                // only do Sh calc for all S wave legs in phase, otherwise zeros
                for (int i = 0; i < dist.length; i++) {
                    Arrival arrival = arrivalAtIndex(i, phase);
                    if (isAmpSH) {
                        amp[i] = arrival.getAmplitudeFactorSH();
                    } else {
                        amp[i] = arrival.getAmplitudeFactorPSV();
                    }
                }
            }
            out = amp;
        } else if (axisType==AxisType.phase ||
                axisType==AxisType.phasepsv ||
                axisType==AxisType.phasesh  ||
                axisType==AxisType.phasedeg ||
                axisType==AxisType.phasedegpsv ||
                axisType==AxisType.phasedegsh  ||
                axisType==AxisType.unwrapphasedeg ||
                axisType==AxisType.unwrapphasedegpsv ||
                axisType==AxisType.unwrapphasedegsh
        ) {
            boolean isAmpSH = axisType==AxisType.phasesh || axisType==AxisType.phasedegsh || axisType==AxisType.unwrapphasedegsh;
            double[] dist = phase.getDist();
            double[] phaseShift = new double[dist.length];
            if (! isAmpSH || phase.isAllSWave()) {
                // only do Sh calc for all S wave legs in phase, otherwise zeros
                for (int i = 0; i < dist.length; i++) {
                    Arrival arrival = arrivalAtIndex(i, phase);
                    SeismicPhaseReflTransHolder reflTransHolder;
                    if (isAmpSH) {
                        phaseShift[i] = arrival.getReflTransSH().getPhase();
                    } else {
                        phaseShift[i] = arrival.getReflTransPSV().getPhase();
                    }
                }
            }
            if (axisType==AxisType.unwrapphasedeg || axisType==AxisType.unwrapphasedegpsv || axisType==AxisType.unwrapphasedegsh) {
                double prev = phaseShift[phaseShift.length-1];
                double pishift = 0;
                phaseShift[phaseShift.length-1] += pishift;
                if (phaseShift[phaseShift.length-1] > Math.PI) {
                    pishift -= TWOPI;
                    phaseShift[phaseShift.length-1] -= TWOPI;
                } else if (phaseShift[phaseShift.length-1] <  -1*Math.PI) {
                    pishift += TWOPI;
                    phaseShift[phaseShift.length-1] += TWOPI;
                }
                for (int i = phaseShift.length-2; i >= 0; i--) {
                    if (prev-phaseShift[i] > Math.PI) {
                        pishift += TWOPI;
                    } else if (phaseShift[i] - prev > Math.PI) {
                        pishift -= TWOPI;
                    }
                    prev = phaseShift[i];
                    phaseShift[i] += pishift;
                }
            }
            if (axisType==AxisType.phasedeg ||
                    axisType==AxisType.phasedegpsv ||
                    axisType==AxisType.phasedegsh ||
                    axisType==AxisType.unwrapphasedeg ||
                    axisType==AxisType.unwrapphasedegpsv ||
                    axisType==AxisType.unwrapphasedegsh) {
                for (int i = 0; i < phaseShift.length; i++) {
                    phaseShift[i] *= RtoD;
                }
            }
            out = phaseShift;
        } else if (axisType==AxisType.intcaustic) {
            double[] dist = phase.getDist();
            double[] caustics = new double[dist.length];
            for (int i = 0; i < dist.length; i++) {
                Arrival arrival = arrivalAtIndex(i, phase);
                caustics[i] = arrival.getReflTransPSV().getInternalCaustics();
            }
            out = caustics;
        } else if (axisType==AxisType.geospread) {
            double[] dist = phase.getDist();
            double[] amp = new double[dist.length];
            for (int i = 0; i < dist.length; i++) {
                Arrival arrival = arrivalAtIndex(i, phase);
                amp[i] = arrival.getAmplitudeGeometricSpreadingFactor();
            }
            out = amp;
        } else if (axisType==AxisType.refltran ||
                axisType==AxisType.refltranpsv ||
                axisType==AxisType.refltransh) {
            boolean isSH = axisType==AxisType.refltransh;
            double[] dist = phase.getDist();
            double[] amp = new double[dist.length];

            if ( ! isSH || phase.isAllSWave()) {
                // only do Sh calc for all S wave legs in phase, otherwise zeros
                for (int i = 0; i < dist.length; i++) {
                    Arrival arrival = arrivalAtIndex(i, phase);
                    if (isSH) {
                        amp[i] = arrival.getEnergyFluxFactorReflTransSH();
                    } else {
                        amp[i] = arrival.getEnergyFluxFactorReflTransPSV();
                        if (amp[i] == 0.0) {
                            System.out.println(arrival);
                            System.out.println("index: "+arrival.getRayParamIndex());
                        }
                    }
                }
            }
            out = amp;
        } else if (axisType == AxisType.tstar) {
            out = new double[phase.getRayParams().length];
            for (int i = 0; i < out.length; i++) {
                Arrival arrival = arrivalAtIndex(i, phase);
                out[i] = arrival.calcTStar();
            }
        } else if (axisType == AxisType.attenuation) {
            out = new double[phase.getRayParams().length];
            for (int i = 0; i < out.length; i++) {
                Arrival arrival = arrivalAtIndex(i, phase);
                out[i] = arrival.calcAttenuation(sourceArgs.getAttenuationFrequency(), sourceArgs.getNumFrequencies());
            }
        } else if (axisType == AxisType.index) {
            out = new double[phase.getRayParams().length];
            // maxIdx is index of max rp < minIdx
            for (int i = phase.getMaxRayParamIndex(); i <= phase.getMinRayParamIndex(); i++) {
                out[i-phase.getMaxRayParamIndex()] = i;
            }
        } else if (axisType==AxisType.energygeospread) {
            double[] dist = phase.getDist();
            double[] amp = new double[dist.length];
            for (int i = 0; i < dist.length; i++) {
                Arrival arrival = arrivalAtIndex(i, phase);
                amp[i] = arrival.getEnergyGeometricSpreadingFactor();
            }
            out = amp;
        } else if (axisType==AxisType.pathlength) {
            out = new double[phase.getRayParams().length];
            for (int i = 0; i < out.length; i++) {
                Arrival arrival = arrivalAtIndex(i, phase);
                out[i] = arrival.calcPathLength();
            }
        } else {
            throw new IllegalArgumentException("Unknown axisType: "+axisType);
        }
        double[] rayParams = phase.getRayParams();
        if (ensure180) {
            double[] dist = new double[phase.getDist().length];
            System.arraycopy(phase.getDist(), 0, dist, 0, dist.length);
            // insert extra values, linearly interpolated, if spans 180 deg
            int wrapMinIndex = (int)Math.round(Math.floor(phase.getMinDistance()/Math.PI));
            int wrapMaxIndex = (int)Math.round(Math.ceil(phase.getMaxDistance()/Math.PI));
            for (int j = wrapMinIndex; j <= wrapMaxIndex; j++) {
                double wrapRadian = j*Math.PI;
                for (int i=1; i < out.length; i++) {
                    if ((dist[i-1] < wrapRadian && wrapRadian < dist[i] ) || (dist[i-1] > wrapRadian &&  wrapRadian > dist[i]) ) {
                        // dist spans a multiple of PI, repeated ray params are already a break so don't interpolate
                        double[] outSeg = new double[out.length+1];
                        double[] distSeg = new double[out.length+1];
                        double[] rpSeg = new double[rayParams.length+1];
                        System.arraycopy(out, 0, outSeg, 0, i);
                        System.arraycopy(dist, 0, distSeg, 0, i);
                        System.arraycopy(rayParams, 0, rpSeg, 0, i);
                        outSeg[i] = LinearInterpolation.linearInterp(dist[i-1], out[i-1], dist[i], out[i], wrapRadian);
                        distSeg[i] = wrapRadian;
                        rpSeg[i] = LinearInterpolation.linearInterp(dist[i-1], rayParams[i-1], dist[i], rayParams[i], wrapRadian);
                        System.arraycopy(out, i, outSeg, i+1, out.length-i);
                        System.arraycopy(dist, i, distSeg, i+1, out.length-i);
                        System.arraycopy(rayParams, i, rpSeg, i+1, out.length-i);
                        out = outSeg;
                        dist = distSeg;
                        rayParams = rpSeg;
                        break;
                    }
                }
            }
            if (axisType== AxisType.degree180) {
                for (int j = 0; j < out.length; j++) {
                    out[j] = Math.abs(out[j] % 360.0);
                    if (out[j] > 180.0) {
                        out[j] = 360.0 - out[j];
                    }
                }
            } else if (axisType == AxisType.radian180) {
                for (int j = 0; j < out.length; j++) {
                    out[j] = Math.abs(out[j] % (2*Math.PI));
                    if (out[j] > Math.PI) {
                        out[j] = 2*Math.PI - out[j];
                    }
                }
            } else if (axisType == AxisType.kilometer180) {
                double km180 = phase.getTauModel().getRadiusOfEarth()*Math.PI;
                for (int j = 0; j < out.length; j++) {
                    out[j] = Math.abs(out[j] % (2*km180));
                    if (out[j] > km180) {
                        out[j] = 2*km180 - out[j];
                    }
                }
            }
        }

        List<double[]> splitCurve;
        if (! flatPhase) {
            // repeated ray parameters indicate break in curve, split into segments
            splitCurve = SeismicPhase.splitForRepeatRayParam(rayParams, out);
        } else {
            splitCurve = List.of(out);
        }
        return splitCurve;
    }

    public Arrival arrivalAtIndex(int i, SeismicPhase phase) throws SlownessModelException, TauModelException {
        RayParamIndexRay rc = new RayParamIndexRay(i,
                modelArgs.getTauModel().getVelocityModel().getSphericalDistCalc());
        rc.setSeismicSource(sourceArgs.getSeismicSource());
        rc.setAzimuth(azimuth);
        rc.setDescription("Index "+i);
        return rc.calculate(phase).get(0);
    }

    public void printResult(PrintWriter writer, List<XYPlottingData> xyPlots) throws TauPException {
        XYPlotOutput xyOut = new XYPlotOutput(xyPlots);
        String title = modelArgs.getTauModel().getModelName();
        if (!getSourceDepths().isEmpty()) {
            title +=" (h=" + depthsToString(getSourceDepths()) + " km)";
        }
        xyOut.setTitle(title);
        xyOut.setColoringArgs(coloring);
        List<PhaseName> phaseNameList = parsePhaseNameList();
        xyOut.setPhaseNames(phaseNameList);
        xyOut.setxAxisMinMax(xAxisMinMax);
        xyOut.setyAxisMinMax(yAxisMinMax);
        xyOut.setXLabel((isxAxisLog()?"Log ":"")+axisLabel(xAxisType));
        xyOut.setYLabel((isyAxisLog()?"Log ":"")+axisLabel(yAxisType));
        if (yAxisType == AxisType.maxdepth) {
            xyOut.setyAxisInvert(true);
        }
        if (outputTypeArgs.isJSON()) {

            CurveResult curveResult = new CurveResult(modelArgs.getModelName(),
                    getSourceDepths(), getReceiverDepths(),
                    getPhaseArgs().parsePhaseNameList(),
                    getScatterer(), xyOut);
            GsonBuilder gsonBuilder = GsonUtil.createGsonBuilder();
            writer.println(gsonBuilder.create().toJson(curveResult));
            writer.flush();
        } else if (outputTypeArgs.isText()) {
            xyOut.printAsGmtText(writer);
        } else if (outputTypeArgs.isGMT()) {
            xyOut.printAsGmtScript(writer, toolNameFromClass(this.getClass()), getCmdLineArgs(), outputTypeArgs, legendArgs);
        } else if (outputTypeArgs.isSVG() || outputTypeArgs.isHTML()) {
            String cssExtra = "";
            switch (coloring.getColoring()) {
                case auto:
                    break;
                case phase:
                    cssExtra += SvgUtil.createPhaseColorCSS(phaseNameList, coloring);
                    break;
                case wavetype:
                    cssExtra += SvgUtil.createWaveTypeColorCSS(coloring);
                    break;
                default:
                    cssExtra += SvgUtil.createNoneColorCSS(coloring);
            }
            if (outputTypeArgs.isSVG()) {
                xyOut.printAsSvg(writer, toolNameFromClass(this.getClass()), getCmdLineArgs(),
                        outputTypeArgs.getPixelWidth(),
                        cssExtra, legendArgs);
            } else {
                xyOut.printAsHtml(writer, toolNameFromClass(this.getClass()), getCmdLineArgs(),
                        outputTypeArgs.getPixelWidth(),
                        cssExtra, legendArgs);
            }
        } else {
            throw new IllegalArgumentException("Unknown output format: " + outputTypeArgs.getOutputFormat());
        }
        writer.flush();
    }

    @Override
    public void destroy() throws TauPException {

    }

    /**
     * True if the axis type is distance-like.
     *
     */
    public static boolean axisIsDistanceLike(AxisType axisType) {
        return axisType == AxisType.degree
                || axisType == AxisType.degree180
                || axisType == AxisType.radian
                || axisType == AxisType.radian180
                || axisType == AxisType.kilometer
                || axisType == AxisType.kilometer180;
    }

    /**
     * True if the axis type is time.
     */
    public static boolean axisIsTimeLike(AxisType axisType) {
        return axisType == AxisType.time;
    }

    @Override
    public void validateArguments() throws TauModelException {
        if ((AxisType.needsDensity(xAxisType) || AxisType.needsDensity(yAxisType)) && modelArgs.getTauModel().getVelocityModel().densityIsDefault()) {
            throw new TauModelException("model "+modelArgs.getModelName()+" does not include density, but "+xAxisType+"/"+yAxisType+" requires density.");
        }
        if ((AxisType.needsQ(xAxisType) || AxisType.needsQ(yAxisType)) && modelArgs.getTauModel().getVelocityModel().QIsDefault()) {
            throw new TauModelException("model "+modelArgs.getModelName()+" does not include Q, but "
                    +xAxisType+"/"+yAxisType+" requires Q. Please choose a different model.");
        }
        sourceArgs.validateArguments();
        if (sourceArgs.hasStrikeDipRake() && azimuth == null) {
            throw new TauModelException("strike,dip,rake requires azimuth");
        }
    }

    public AxisType getxAxisType() {
        return xAxisType;
    }

    @CommandLine.Option(names = {"-x", "--xaxis"},
            paramLabel = "type",
            description = "X axis data type, default is ${DEFAULT-VALUE}, one of ${COMPLETION-CANDIDATES}",
            defaultValue = "degree180")
    public void setxAxisType(AxisType xAxisType) {
        this.xAxisType = xAxisType;
    }

    public AxisType getyAxisType() {
        return yAxisType;
    }

    @CommandLine.Option(names = {"-y", "--yaxis"},
            paramLabel = "type",
            description = "Y axis data type, default is ${DEFAULT-VALUE}, one of ${COMPLETION-CANDIDATES}",
            defaultValue = "time")
    public void setyAxisType(AxisType yAxisType) {
        this.yAxisType = yAxisType;
    }

    public double[] getxAxisMinMax() {
        return xAxisMinMax;
    }

    @CommandLine.Option(names = "--xminmax",
            arity = "2",
            paramLabel = "x",
            description = "min and max x axis for plotting")
    public void setxAxisMinMax(double[] xAxisMinMax) {
        this.xAxisMinMax = xAxisMinMax;
    }

    public double[] getyAxisMinMax() {
        return yAxisMinMax;
    }

    @CommandLine.Option(names = "--yminmax",
            arity = "2",
            paramLabel = "y",
            description = "min and max y axis for plotting")
    public void setyAxisMinMax(double[] yAxisMinMax) {
        this.yAxisMinMax = yAxisMinMax;
    }

    public boolean isxAxisAbs() {
        return xAxisAbs;
    }

    @CommandLine.Option(names = "--xabs", description = "X axis is absolute value")
    public void setxAxisAbs(boolean xAxisAbs) {
        this.xAxisAbs = xAxisAbs;
    }

    public boolean isyAxisAbs() {
        return yAxisAbs;
    }

    @CommandLine.Option(names = "--yabs", description = "Y axis is absolute value")
    public void setyAxisAbs(boolean yAxisAbs) {
        this.yAxisAbs = yAxisAbs;
    }

    public boolean isxAxisLog() {
        return xAxisLog;
    }

    @CommandLine.Option(names = "--xlog", description = "X axis is log")
    public void setxAxisLog(boolean xAxisLog) {
        this.xAxisLog = xAxisLog;
    }

    public boolean isyAxisLog() {
        return yAxisLog;
    }

    @CommandLine.Option(names = "--ylog", description = "Y axis is log")
    public void setyAxisLog(boolean yAxisLog) {
        this.yAxisLog = yAxisLog;
    }

    public String axisLabel(AxisType axisType) {
        switch (axisType) {
            case amp:
                return "Amplitude (m) PSv,Sh "+Outputs.formatDistanceNoPad(sourceArgs.getMw())+" Mw";
            case ampsh:
                return "Amplitude (m) Sh "+Outputs.formatDistanceNoPad(sourceArgs.getMw())+" Mw";
            case amppsv:
                return "Amplitude (m) PSv "+Outputs.formatDistanceNoPad(sourceArgs.getMw())+" Mw";
            case phase:
                return "Phase (rad) PSv,Sh ";
            case phasesh:
                return "Phase (rad) Sh ";
            case phasepsv:
                return "Phase (rad) PSv ";
            case phasedeg:
                return "Phase (deg) PSv,Sh ";
            case phasedegsh:
                return "Phase (deg) Sh ";
            case phasedegpsv:
                return "Phase (deg) PSv ";
            case unwrapphasedeg:
                return "Unwrapped Phase (deg) PSv,Sh ";
            case unwrapphasedegpsv:
                return "Unwrapped Phase (deg) Sh ";
            case unwrapphasedegsh:
                return "Unwrapped Phase (deg) Sh ";
            case intcaustic:
                return "Internal Caustic Count";
            case time:
                return "Time (s)";
            case degree:
            case degree180:
                return "Degrees";
            case radian:
            case radian180:
                return "Radian";
            case rayparamrad:
                return "Ray Param (s/rad)";
            case rayparamdeg:
                return "Ray Param (s/deg)";
            case rayparamkm:
                return "Ray Param (s/km)";
            case tau:
                return "Tau";
            case kilometer:
            case kilometer180:
                return "Kilometers";
            case index:
                return "Index";
            case geospread:
                return "Geometric Spreading (1/km)";
            case energygeospread:
                return "Energy Geometric Spreading (1/km2)";
            case takeoffangle:
                return "Takeoff Angle (deg)";
            case incidentangle:
                return "Incident Angle (deg)";
            case maxdepth:
                return "Max Depth (km)";
            case dpddelta:
                return "dp/ddelta (rad)";
            case dpddeg:
                return "dp/ddelta (deg)";
            case dtakeoffddeg:
                return "dtakeoff/ddelta (deg)";
            case dincidentddeg:
                return "dincident/ddelta (deg)";
            case refltran:
                return "Energy Flux Factor Reflection/Transmission Coef. PSv,Sh";
            case refltranpsv:
                return "Energy Flux Factor Reflection/Transmission Coef. PSv";
            case refltransh:
                return "Energy Flux Factor Reflection/Transmission Coef. Sh";
            case pathlength:
                return "Path Length (km)";
            case radiation:
                return "PSvSh Radiation Pattern";
            case radiationpsv:
                return "PSv Radiation Pattern";
            case radiationsh:
                return "Sh Radiation Pattern";
            default:
                return axisType.name();
        }
    }


    public boolean isReduceTime() {
        return reduceVelKm != null || reduceVelDeg != null;
    }

    protected String relativePhaseName = "";

    public String getRelativePhaseName() {
        return relativePhaseName;
    }

    @CommandLine.Option(names = "--rel",
            paramLabel = "phase",
            description = "plot relative to the given phase, no effect unless distance/time")
    public void setRelativePhaseName(String relativePhaseName) {
        this.relativePhaseName = relativePhaseName;
    }

    /**
     * @return reducing velocity in degrees/second. The internal usage is
     *          radians/second.
     */
    public double getReduceVelRadian() {
        if (reduceVelKm != null) {
            try {
                return reduceVelKm / modelArgs.getTauModel().getRadiusOfEarth();
            } catch (TauModelException e) {
                throw new RuntimeException(e);
            }
        }
        if (reduceVelDeg != null) {
            return reduceVelDeg * Math.PI / 180.0;
        }
        return 0;
    }
    public Double getReduceVelDeg() {
        return reduceVelDeg;
    }

    /**
     * set the reducing velocity, in degrees/second. The internal representation
     * is radians/second.
     */

    @CommandLine.Option(names = "--reddeg",
            paramLabel = "deg/s",
            description = "outputs curves with a reducing velocity (deg/sec), no effect if axis is not distance-like/time")
    public void setReduceVelDeg(double reduceVel) {
        if(reduceVel != 0.0) {
            redVelString = reduceVel+" deg/s";
            this.reduceVelDeg = reduceVel;
        }
    }

    /**
     * @return reducing velocity in kilometers/second. The internal usage is
     *          radians/second.
     */
    public Double getReduceVelKm() {
        return reduceVelKm;
    }

    public Double reduceVelForAxis(AxisType axisType) throws TauModelException {
        if (axisType==AxisType.degree || axisType==AxisType.degree180) {
            if (getReduceVelDeg() != null) {
                return getReduceVelDeg();
            } else if (getReduceVelKm() != null) {
                return getReduceVelRadian() * 180/Math.PI;
            }
        } else if (axisType==AxisType.kilometer || axisType==AxisType.kilometer180) {
            if (getReduceVelKm() != null) {
                return getReduceVelKm();
            } else if (getReduceVelDeg() != 0) {
                return getReduceVelRadian() * modelArgs.getTauModel().getRadiusOfEarth();
            }
        } else if (axisType==AxisType.radian) {
            return getReduceVelRadian();
        }
        throw new IllegalArgumentException("axis type not distance-like: "+axisType);

    }

    /**
     * set the reducing velocity, in kilometers/second. The internal
     * representation is radians/second.
     */
    @CommandLine.Option(names = "--redkm",
            paramLabel = "km/s",
            description = "outputs curves with a reducing velocity (km/sec), no effect if axis is not distance-like/time")
    public void setReduceVelKm(double reduceVel) {
        redVelString = reduceVel+" km/s";
        if(reduceVel != 0.0) {
            this.reduceVelKm = reduceVel;
        } else {
            throw new IllegalArgumentException("Reducing velocity must be positive: "+reduceVel);
        }
    }

    public String getRedVelLabel() {
        return redVelString;
    }

    protected AxisType xAxisType = AxisType.degree;
    protected AxisType yAxisType = AxisType.time;


    @CommandLine.Mixin
    SeismicSourceArgs sourceArgs = new SeismicSourceArgs();

    @CommandLine.Option(names="--az", description="azimuth in degrees, for amp calculations")
    protected Double azimuth = null;

    protected boolean xAxisAbs = false;
    protected boolean yAxisAbs = false;
    protected boolean xAxisLog = false;
    protected boolean yAxisLog = false;

    /**
     * the reducing velocity to use if reduceTime == true, in units of
     * radians/second .
     */
    protected Double reduceVelDeg = null;
    protected Double reduceVelKm = null;

    protected String redVelString = "";

    protected double[] xAxisMinMax = new double[0];
    protected double[] yAxisMinMax = new double[0];

    @CommandLine.Mixin
    GraphicOutputTypeArgs outputTypeArgs;

    @CommandLine.Mixin
    ColoringArgs coloring = new ColoringArgs();

    @CommandLine.Mixin
    LegendArgs legendArgs = new LegendArgs();

    @Override
    public String getOutputFormat() {
        return outputTypeArgs.getOutputFormat();
    }

    @Override
    public String getOutFileExtension() {
        return outputTypeArgs.getOutFileExtension();
    }

    public void setxMinMax(double min, double max) {
        if (min < max) {
            xAxisMinMax = new double[]{min, max};
        } else {
            throw new IllegalArgumentException("min must be < max: "+min+" < "+max);
        }
    }
    public void setyMinMax(double min, double max) {
        if (min < max) {
            yAxisMinMax = new double[]{min, max};
        } else {
            throw new IllegalArgumentException("min must be < max: "+min+" < "+max);
        }
    }
}
