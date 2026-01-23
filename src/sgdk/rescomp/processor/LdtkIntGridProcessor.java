package sgdk.rescomp.processor;

import java.security.InvalidParameterException;

import sgdk.rescomp.Compiler;
import sgdk.rescomp.Processor;
import sgdk.rescomp.Resource;
import sgdk.rescomp.resource.Map;
import sgdk.rescomp.resource.Tileset;
import sgdk.rescomp.tool.Util;
import sgdk.rescomp.type.Basics.Compression;
import sgdk.rescomp.type.Basics.TileOrdering;
import sgdk.rescomp.type.LDTK.LDTKIntGrid;
import sgdk.rescomp.resource.IntGrid;
import sgdk.tool.FileUtil;
import sgdk.tool.StringUtil;
import java.util.ArrayList;

public class LdtkIntGridProcessor implements Processor {
  @Override
  public String getId() {
    return "LDTK_INTGRID";
  }

  @Override
  public Resource execute(String[] fields) throws Exception {
    if (fields.length < 5) {
      System.out.println("Wrong LDTK_INTGRID definition");
      System.out.println("LDTK_INTGRID name \"ldtk_file\" \"level_id\" \"layer_id\" [ts_compression [map_compression [map_base [ordering]]]]");
      System.out.println("  name              IntGrid variable name");
      System.out.println("  ldtk_file         path of the input ldtk file (LDtk json file)");
      System.out.println("  level_id          level id we want to extract map data from.");
      System.out.println("  layer_id          layer name we want to extract map data from.");
      System.out.println("  dimensions        \"2D\" or \"Flat\" (default)");
      System.out.println("  grid_size         8, 16, 32 (8x8 default) pixel dimension for the output grid");
      return null;
    }
    // get resource id
    final String id = fields[1];
    // get input file
    final String fileIn = FileUtil.adjustPath(Compiler.resDir, fields[2]);

    // add resource file (used for deps generation)
    Compiler.addResourceFile(fileIn);

    final String levelName = fields[3];
    final String layerName = fields[4];
    final boolean is2D = !fields[5].equals("Flat");
    final int gridSize = fields[6] == null ? 8 : Integer.parseInt(fields[6]);

    // get the grid from the level and convert to resource
    LDTKIntGrid grid = new LDTKIntGrid(id, fileIn, levelName, layerName, gridSize);
    final IntGrid resource = new IntGrid(id, grid.getData(), grid.getScaledW(), is2D);

    return resource;
  }
}
