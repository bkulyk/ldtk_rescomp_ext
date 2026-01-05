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
import sgdk.rescomp.type.TMX.TMXMap;
import sgdk.rescomp.type.LDTK.LDTKLevel;
import sgdk.tool.FileUtil;
import sgdk.tool.StringUtil;

public class LdtkMapProcessor implements Processor {
  @Override
  public String getId() {
    return "LDTK_MAP";
  }

  @Override
  public Resource execute(String[] fields) throws Exception {
    if (fields.length < 5) {
      System.out.println("Wrong LDTK_MAP definition");
      System.out.println("LDTK_MAP name \"ldtk_file\" \"level_id\" \"layer_id\" [ts_compression [map_compression [map_base [ordering]]]]");
      System.out.println("  name              Map variable name");
      System.out.println("  ldtk_file         path of the input ldtk file (LDtk json file)");
      System.out.println("  level_id          level id we want to extract map data from.");
      System.out.println("  layer_id          layer name we want to extract map data from.");
      System.out.println("  ts_compression    compression type for tileset, accepted values:");
      System.out.println("                       -1 / BEST / AUTO = use best compression");
      System.out.println("                        0 / NONE        = no compression (default)");
      System.out.println("                        1 / APLIB       = aplib library (good compression ratio but slow)");
      System.out.println("                        2 / FAST / LZ4W = custom lz4 compression (average compression ratio but fast)");
      System.out.println("  map_compression   compression type for map (same accepted values then 'ts_compression')");
      System.out.println("  map_base          define the base tilemap value, useful to set a default priority, palette and base tile index offset");
      System.out.println("                        using a base tile index offset (static tile allocation) allow to use faster MAP decoding function internally.");
      System.out.println("  ordering          define the map process order, accepted values:");
      System.out.println("                        ROW             = process per row (default)");
      System.out.println("                        COLUMN          = process per column");

      return null;
    }

    // get resource id
    final String id = fields[1];
    // get input file
    final String fileIn = FileUtil.adjustPath(Compiler.resDir, fields[2]);

    // add resource file (used for deps generation)
    Compiler.addResourceFile(fileIn);

    // TMX file
    // get layer name
    final String levelName = fields[3];
    final String layerName = fields[4];

    // get compression value
    Compression tileSetCompression = Compression.NONE;
    if (fields.length >= 5)
      tileSetCompression = Util.getCompression(fields[5]);

    Compression mapCompression = Compression.NONE;

    if (fields.length >= 6)
      mapCompression = Util.getCompression(fields[6]);

    // get map base
    int mapBase = 0;
    if (fields.length >= 8)
      mapBase = StringUtil.parseInt(fields[7], 0);

    // get tile ordering value
    TileOrdering order = TileOrdering.ROW;
    if (fields.length >= 9)
      order = Util.getTileOrdering(fields[8]);

    final LDTKLevel ldtkLevel = new LDTKLevel(fileIn,levelName, layerName);

    // then build MAP from TMX Map
    return new Map(
      id,
      ldtkLevel.getMapImage(),
      ldtkLevel.wPx,
      ldtkLevel.hPx,
      mapBase,
      ldtkLevel.metaTileSize(),
      ldtkLevel.getTilesets(id, tileSetCompression, false, order),
      mapCompression,
      true
    );
  }
}
