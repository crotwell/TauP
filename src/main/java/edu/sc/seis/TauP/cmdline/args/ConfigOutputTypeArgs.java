package edu.sc.seis.TauP.cmdline.args;

import picocli.CommandLine;

public class ConfigOutputTypeArgs extends AbstractOutputTypeArgs {

    public ConfigOutputTypeArgs(String defaultFormat, String filebase) {
        super(filebase);
        setOutputFormat(defaultFormat);
    }

    @CommandLine.ArgGroup(heading = OUTPUTTYPE_HEADING)
    ConfigOutputTypeArgs.ConfigOutputType outputType = new ConfigOutputTypeArgs.ConfigOutputType();

    @Override
    public void setOutputFormat(String oType) {
        outputType._isText = false;
        outputType._isJSON = false;
        outputType._isToml = false;
        if (oType.equalsIgnoreCase(OutputTypes.TEXT)) {
            outputType._isText = true;
        } else if (oType.equalsIgnoreCase(OutputTypes.JSON)) {
            outputType._isJSON = true;
        } else if (oType.equalsIgnoreCase(OutputTypes.TOML)) {
            outputType._isToml = true;
        } else {
            throw new ArgumentValidationException("output type "+oType+" not recognized.");
        }
    }

    @Override
    public String getOutputFormat() {
        if (outputType._isToml) {
            return OutputTypes.TOML;
        } else if (outputType._isJSON) {
            return OutputTypes.JSON;
        }
        return OutputTypes.TEXT;
    }

    @Override
    public String getOutFileExtension() {
        String ext;
        if (extension != null) {
            return extension;
        } else {
            ext = OutputTypes.TOML;
        }
        if (isJSON()) {
            ext = OutputTypes.JSON;
        } else if (isText()) {
            ext = OutputTypes.TEXT;
        }
        return ext;
    }

    public boolean isText() {
        return outputType._isText;
    }
    public boolean isToml() {
        return outputType._isToml;
    }
    public boolean isJSON() {
        return outputType._isJSON;
    }

    static class ConfigOutputType {
        @CommandLine.Option(names = {"--text"}, required = true, description = "outputs as Text")
        boolean _isText = false;
        @CommandLine.Option(names = {"--json"}, required = true, description = "outputs as JSON")
        boolean _isJSON = false;
        @CommandLine.Option(names = {"--toml"}, required = true, description = "outputs as TOML")
        boolean _isToml = false;
    }
}
