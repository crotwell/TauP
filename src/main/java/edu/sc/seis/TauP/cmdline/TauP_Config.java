package edu.sc.seis.TauP.cmdline;

import edu.sc.seis.TauP.TauPConfig;
import edu.sc.seis.TauP.TauPConfiguration;
import edu.sc.seis.TauP.TauPException;
import edu.sc.seis.TauP.cmdline.args.AbstractOutputTypeArgs;
import edu.sc.seis.TauP.cmdline.args.ConfigOutputTypeArgs;
import io.github.wasabithumb.jtoml.JToml;
import io.github.wasabithumb.jtoml.option.JTomlOption;
import io.github.wasabithumb.jtoml.option.JTomlOptions;
import io.github.wasabithumb.jtoml.option.prop.IndentationPolicy;
import io.github.wasabithumb.jtoml.value.table.TomlTable;
import picocli.CommandLine;

import java.io.IOException;
import java.io.PrintWriter;

import static edu.sc.seis.TauP.cmdline.TauP_Tool.OPTIONS_HEADING;
import static edu.sc.seis.TauP.cmdline.args.OutputTypes.TAUP;
import static edu.sc.seis.TauP.cmdline.args.OutputTypes.TOML;


@CommandLine.Command(name = "config",
        description = "Show configuration values.",
        defaultValueProvider = TauPConfiguration.class,
        optionListHeading = OPTIONS_HEADING,
        usageHelpAutoWidth = true)
public class TauP_Config extends TauP_Tool {

    public TauP_Config() {
        super(new ConfigOutputTypeArgs(TOML, AbstractOutputTypeArgs.STDOUT_FILENAME));
        outputTypeArgs = (ConfigOutputTypeArgs)abstractOutputTypeArgs;
    }

    @Override
    public String getOutputFormat() {
        return outputTypeArgs.getOutputFormat();
    }

    @Override
    public void init() throws TauPException {

    }

    @Override
    public void start() throws IOException, TauPException {
        if (show) {
            PrintWriter writer = outputTypeArgs.createWriter(spec.commandLine().getOut());
            if (outputTypeArgs.isToml()) {
                TomlTable table = toolProps.getConfig();
                JToml toml = JToml.jToml(JTomlOptions.builder()
                        .set(JTomlOption.INDENTATION, IndentationPolicy.NONE)
                        .build()
                );
                toml.write(writer, table);
            } else {
                System.err.println("Unknown output type: "+getOutputFormat());
            }
            writer.flush();
            writer.close();
        } else {
            System.err.println("Unknown cmd args given?");
        }
    }

    @Override
    public void destroy() throws TauPException {

    }

    @Override
    public void validateArguments() throws TauPException {
    }

    @CommandLine.Mixin
    ConfigOutputTypeArgs outputTypeArgs;


    @CommandLine.Option(names="--show",
            description="show current configuration")
    public boolean show = false;

}
