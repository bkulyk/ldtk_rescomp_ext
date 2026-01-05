package sgdk.rescomp.type;

import java.io.FileNotFoundException;
import java.io.UnsupportedEncodingException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.json.JSONArray;
import org.json.JSONObject;

import sgdk.rescomp.Compiler;
import sgdk.rescomp.type.Tile;
import sgdk.rescomp.type.Basics.Compression;
import sgdk.rescomp.type.Basics.TileOrdering;
import sgdk.rescomp.type.Basics.TileOptimization;
import sgdk.rescomp.type.SObject;
import sgdk.rescomp.type.SField;
import sgdk.rescomp.type.TField;
import sgdk.rescomp.type.SFieldDef.SGDKObjectType;
import sgdk.rescomp.type.TFieldDef.TiledObjectType;
import sgdk.rescomp.Resource;
import sgdk.rescomp.resource.Objects;
import sgdk.rescomp.resource.Tileset;
import sgdk.rescomp.tool.Util;
import sgdk.tool.FileUtil;
import sgdk.tool.ImageUtil;
import sgdk.tool.StringUtil;

public class LDTK {
  public static class LDTKBase {
    protected JSONObject root;
    protected String file;

    protected void parseJson(String file) throws IllegalArgumentException, UnsupportedEncodingException {
      byte[] fileData = FileUtil.load(file, false);
      if (fileData == null) {
        throw new IllegalArgumentException("Failed to load LDTK file: " + file + " (file not found or cannot be read)");
      }

      // Parse JSON
      String fileContents = new String(fileData, "UTF-8");
      this.root = new JSONObject(fileContents);
    }

    protected List<JSONObject> getLayersByPrefix(JSONObject level, String namePrefix) {
      JSONArray layers = level.getJSONArray("layerInstances");

      List<JSONObject> matches = new ArrayList<>();
      for (int z = layers.length() -1; z >= 0; z-- ) {
        JSONObject layer = layers.getJSONObject(z);
        if (layer.getString("__identifier").startsWith(namePrefix)) {
          matches.add(layer);
        }
      }

      return matches;
    }

    protected JSONObject getLevelById(String levelName) throws Exception {
      JSONArray levels = root.getJSONArray("levels");

      for (int i = 0; i < levels.length(); i++) {
        JSONObject level = levels.getJSONObject(i);
        if (level.getString("identifier").equals(levelName)) {
          return level;
        }
      }

      throw new Exception("Level " + levelName + " was not found in file " + file);
    }

    protected JSONObject getLayerByID(JSONObject level, String layerName) throws Exception {
      JSONArray layers = level.getJSONArray("layerInstances");
      for (int i = 0; i < layers.length(); i++) {
        JSONObject layer = layers.getJSONObject(i);
        if (layer.getString("__identifier").equals(layerName)) {
          return layer;
        }
      }

      return null;
    }

    public ArrayList<String> getEnum(String identifier) throws Exception {
      JSONArray allEnums = root.getJSONObject("defs").getJSONArray("enums");

      // find the enum we care about
      JSONObject targetEnum = null;
      for (int i = 0; i < allEnums.length(); i++) {
        JSONObject currentEnum = allEnums.getJSONObject(i);

        if (currentEnum.getString("identifier").equals(identifier)) {
          targetEnum = currentEnum;
          break;
        }
      }

      if (targetEnum == null) {
        throw new Exception("Enum \"" + identifier + "\" not found in file \"" + file + "\".");
      }

      // extract the values, as list of strings
      ArrayList<String> results = new ArrayList<>();
      JSONArray targetValues = targetEnum.getJSONArray("values");
      for (int i = 0; i < targetValues.length(); i++) {
        JSONObject currentValue = targetValues.getJSONObject(i);
        results.add(currentValue.getString("id"));
      }

      return results;
    }

    public int getEnumValue(String enumType, String enumValue) throws Exception {
      ArrayList<String> values = getEnum(enumType);
      return values.indexOf(enumValue);
    }

    protected static int[] getIntGridData(JSONObject layer, int size, int w, int h, String file) {
      int[] intArray = new int[size];

      final JSONArray intGridTiles = layer.getJSONArray("intGridCsv");
      for (int i = 0; i < intGridTiles.length(); i++) {
        intArray[i] = intGridTiles.getInt(i) > 0 ? 1 : 0;
      }

      return intArray;
    }
  }

  public static class LDTKDoc extends LDTKBase {
    public LDTKDoc(String file) throws Exception {
      this.file = file;
      this.parseJson(file);
    }
  }

  public static class LDTKLevel extends LDTKBase {
    public final String file;
    public final String levelName;
    public final String layerName;
    public final int tileSize;
    public final int w;
    public final int h;
    public final int wPx;
    public final int hPx;
    public final List<LDTK.TileSet> tilesets;
    public final List<LDTK.TileSet> unusedTilesets;
    public final int[] map;
    public final boolean[] prioMap;

    public LDTKLevel(String file, String levelName, String layerName) throws Exception {
      if (!FileUtil.exists(file)) {
        throw new FileNotFoundException("ldtk file '" + file + " not found !");
      }

      this.file = file;
      this.levelName = levelName;
      this.layerName = layerName;
      this.tilesets = new ArrayList<LDTK.TileSet>();
      this.unusedTilesets = new ArrayList<LDTK.TileSet>();

      parseJson(file);
      JSONObject targetLevel = this.getLevelById(levelName);
      this.wPx = targetLevel.getInt("pxWid") ;
      this.hPx = targetLevel.getInt("pxHei") ;

      List<JSONObject> targetLayers = this.getLayersByPrefix(targetLevel, layerName);
      JSONObject targetLayer = targetLayers.getFirst();
      JSONObject prioLayer = this.getLayerByID(targetLevel, layerName + "_priority");

      if (targetLayer == null) {
        // Handle the case where level wasn't found
        throw new Exception("Layer '" + layerName + "' not found in LDtk level: " + levelName);
      }

      // TODO -- they are all expected to be the same
      int gridSize = targetLayers.getFirst().getInt("__gridSize");

      this.w = this.wPx / gridSize;
      this.h = this.hPx / gridSize;

      if ((this.w == 0) || (this.h == 0)) {
        throw new Exception("Null level size in TDlk file: " + file);
      }

      // start getting map data..
      final int[][] mapDataTiles; // seems to be for low priority data
      final int[] mapDataPrior; // seems to be for high priority data

      // if there is a layer with the suffix of " low" or " high"
      mapDataTiles = getMapData(targetLayers, this.w, this.h, this.file);

      // Get priority data if priority layer exists, otherwise create default (all zeros)
      if (prioLayer != null) {
        mapDataPrior = getIntGridData(prioLayer, mapDataTiles.length, this.w, this.h, this.file);
      } else {
        mapDataPrior = new int[mapDataTiles.length];
        Arrays.fill(mapDataPrior, 0);
      }

      for (JSONObject layer : targetLayers) {
        String tileSetPath = layer.optString("__tilesetRelPath", "--bad--");

        if (tileSetPath != "--bad--") {
          TileSet ts = new LDTK.TileSet(file, root, tileSetPath);
          tilesets.add(ts);
          break; // TODO right now they are all the same tileset
        }
      }

      // TODO feels not ideal, but fine for now
      tileSize = this.tilesets.getFirst().getTileSize();

      // start building the map output
      map = new int[mapDataTiles.length];
      // prioMap needs to be sized based on 8x8 tiles, not metatiles
      // each metatile contains (tileSize/8)^2 base tiles
      final int baseTileSize = tileSize / 8;
      prioMap = new boolean[mapDataTiles.length * (baseTileSize * baseTileSize)];

      // now we need to loop over all the tiles in the map and find out if it's
      // h-flipped, v-flipped, axe flipped
      int ind = 0;
      for (int y = 0; y < h;  y++) {
        for (int x = 0; x < w; x++) {
          // throw error if the tile has been rotated, not supported in rescomp yet
          final int v = mapDataTiles[ind][0];
          final boolean hFlip = mapDataTiles[ind][1] != 0;
          final boolean vFlip = mapDataTiles[ind][2] != 0;
          final boolean pFlag = mapDataPrior[ind] != 0;

          // Add 1 to tile index so 0 can represent blank tiles
          // LDtk tile 0 becomes index 1, tile 1 becomes index 2, etc.
          // v == -1 means no tile was placed at this position
          int tileIndex = (v == -1) ? 0 : v + 1;
          map[ind] = (Tile.TILE_ATTR_FULL(0, pFlag, vFlip, hFlip, 0) << 16) | tileIndex;

          // Debug: print when priority is set
          // if (pFlag && tileIndex != 0) {
          //   System.out.println("🎯 Priority tile at (" + x + "," + y + ") tileIndex=" + tileIndex);
          // }

          // Populate prioMap for each 8x8 tile within this metatile
          // Each metatile position needs to fill baseTileSize*baseTileSize entries in prioMap
          int prioInd = ((y * w * baseTileSize) * baseTileSize) + (x * baseTileSize);
          for (int j = 0; j < baseTileSize; j++) {
            for (int i = 0; i < baseTileSize; i++) {
              prioMap[prioInd] = pFlag;
              prioInd++;
            }
            // next row
            prioInd += (w * baseTileSize) - baseTileSize;
          }

          ind++;
        }
      }
    }

    private static int[][] getMapData(List<JSONObject> layers, int w, int h, String file) throws Exception {
      final int[][] results = new int[w * h][3];

      // LDtk does not store blank values, use -1 to mark empty tiles
      // (so we can distinguish from actual tile 0)
      for (int i = 0; i < results.length; i++) {
        results[i] = new int[] { -1, 0, 0 };
      }

      for (JSONObject layer : layers) {
        // System.out.println("🎁 -- work with layer " + layer.getString("__identifier") );

        final JSONArray autoTiles = layer.getJSONArray("autoLayerTiles");
        final JSONArray gridTiles = layer.getJSONArray("gridTiles");

        // deal with both auto tiles and tiles
        final JSONArray[] dataSets = new JSONArray[] { autoTiles, gridTiles };

        // get some basic properties
        int tileW = layer.getInt("__cWid");
        int tileH = layer.getInt("__cHei");
        int gridSize = layer.getInt("__gridSize");

        // validate a little
        if (tileW != w)
          throw new Exception("Layer width do not match map width in LDtk file: " + file);
        if (tileH != h)
          throw new Exception("Layer height do not match map height in LDtk file: " + file + " " + tileH + " != " + h);

        for (int j = 0; j < dataSets.length; j++) {
          for (int i = 0; i < dataSets[j].length(); i++) {
            JSONObject tile = dataSets[j].getJSONObject(i);

            // get position of the tile in the level
            JSONArray px = tile.getJSONArray("px");

            // Convert to grid coordinates
            int gridX = px.getInt(0) / gridSize;
            int gridY = px.getInt(1) / gridSize;

            // the tile value
            int t = tile.getInt("t");

            // set flip bits like tiled so we can just pass a single value instead of an
            // object, lazy
            int flips = tile.getInt("f");
            int hFlip = (flips == 1 || flips == 3 ? 1 : 0);
            int vFlip = (flips == 2 || flips == 3 ? 1 : 0);

            // this is a wee bit lazy, but store the 3 values in an array to encode later
            results[gridY * w + gridX] = new int[] { t, hFlip, vFlip };
          }
        }
      }

      // cast all from int to long
      return results;
    }

    public List<Tileset> getTilesets(String baseId, Compression compression, boolean temp, TileOrdering order) throws Exception {
      final List<Tileset> tilesets = new ArrayList<>();

      int ind = 0;
      for (TileSet tileSet : this.tilesets) {
        tilesets.add(tileSet.getTileset(baseId + "_tileset" + ind++, compression, temp, order));
      }

      return tilesets;
    }

    @Override
    public String toString() {
      return "tileSize=" + tileSize + " - w=" + w + " - h=" + h;
    }

    public TileSet getTilesetFor(int index) {
      return this.tilesets.getFirst();
    }

    public int metaTileSize() {
      return 2;
    }

    public byte[] getMapImage() throws Exception {
      final int mapImageW = w * tileSize;
      final int mapImageH = h * tileSize;
      final byte[] mapImage = new byte[mapImageW * mapImageH];

      byte[] ts = this.tilesets.getFirst().getTilesetImage8bpp(true);

      final byte[] baseTile = new byte[tileSize * tileSize];
      final byte[] transformedTile = new byte[tileSize * tileSize];

      // base tile (8x8) size
      final int baseTileSize = (tileSize / 8);

      int ind = 0;
      for (int yt = 0; yt < h; yt++) {
        for (int xt = 0; xt < w; xt++) {
          final int tile = map[ind];

          final int tileInd = tile & 0xFFFFFF;
          final short tileAttr = (short) ((tile >> 16) & 0xFFFF);

          final boolean hflip = (tileAttr & Tile.TILE_HFLIP_MASK) != 0;
          final boolean vflip = (tileAttr & Tile.TILE_VFLIP_MASK) != 0;

          byte[] imageTile;

          // special case of blank tile
          if (tileInd == 0) {
            Arrays.fill(baseTile, (byte) 0);
            imageTile = baseTile;
          } else {
            // find tileset for this tile
            final TileSet theTileset = getTilesetFor(tileInd);

            // get tile - subtract 1 to convert back to original LDtk tile index
            imageTile = Tile.getImageTile(
              ts,
              theTileset.imageTileWidth * tileSize,
              theTileset.imageTileHeight * tileSize,
              (tileInd - 1) - theTileset.startTileIndex,
              tileSize,
              baseTile
            );
          }

          // need to transform ?
          if (hflip || vflip)
            imageTile = Tile.transformTile(imageTile, tileSize, hflip, vflip, false, transformedTile);

          // convert to 8x8 tile index
          int prioInd = ((yt * w * baseTileSize) * baseTileSize) + (xt * baseTileSize);

          // set priority on each 8x8 tile within this metatile
          for (int j = 0; j < baseTileSize; j++) {
            for (int i = 0; i < baseTileSize; i++) {
              // priority set on this 8x8 tile?
              if (prioMap[prioInd])
                Tile.setPrioTile(imageTile, tileSize, i * 8, j * 8, 8);

              // next tile
              prioInd++;
            }

            // next row
            prioInd += (w * baseTileSize) - baseTileSize;
          }

          // then copy tile
          Tile.copyTile(mapImage, mapImageW, imageTile, xt * tileSize, yt * tileSize, tileSize);

          // next
          ind++;
        }
      }

      return mapImage;
    }
  }

  public static class TileSet { // implements Comparable<TileSet> {
    JSONObject jsonTileSet;
    int startTileIndex;
    int imageTileWidth;
    int imageTileHeight;
    int gridSize;
    String filePath;

    public TileSet(String filePath, JSONObject root, String name) throws Exception {
      super();

      load(root, name);
      this.startTileIndex = 0;
      this.filePath = filePath;

      this.gridSize = jsonTileSet.getInt("tileGridSize");
      this.imageTileWidth = jsonTileSet.getInt("pxWid") / gridSize;
      this.imageTileHeight = jsonTileSet.getInt("pxHei") / gridSize;
    }

    public int getTileSize() {
      return this.gridSize;
    }

    public String getTilesetPath() {
      return Util.getAdjustedPath(jsonTileSet.getString("relPath"), filePath);
    }

    @Override
    public String toString() {
      return "identifier: " + jsonTileSet.getString("identifier") + " uid " + jsonTileSet.getInt("uid");
    }

    private void load(JSONObject root, String name) {
      JSONArray tilesets = root.getJSONObject("defs").getJSONArray("tilesets");

      for (int i = 0; i < tilesets.length(); i++) {
        JSONObject ts = tilesets.getJSONObject(i);

        // kinda sketchy but fine for now
        if (ts.optString("relPath", "").equals(name) || ts.optString("identifier", "").equals(name)) {
          this.jsonTileSet = ts;
        }
      }
    }

    public byte[] getTilesetImage8bpp(boolean cropPalette) throws Exception {
      final byte[] result = ImageUtil.getImageAs8bpp(getTilesetPath(), true, cropPalette);

      // happen when we couldn't retrieve palette data from RGB image
      if (result == null)
        throw new IllegalArgumentException(
          "RGB image '" + getTilesetPath() + "' does not contains palette data (see 'Important note about image format' in the rescomp.txt file"
        );

      return result;
    }

    public Tileset getTileset(String id, Compression compression, boolean temp, TileOrdering order) throws Exception {
      // always add a blank tile if not present for TSX tileset (Tiled does not count it)
      return Tileset.getTileset(id, getTilesetPath(), compression, TileOptimization.ALL, true, temp, order, false);
    }
  }

  public static class Entities extends LDTKBase {
    public final String file;
    public final String levelName;
    public final String layerName;
    public final List<SObject> objects;

    public Entities(
      String baseId,
      String file,
      String levelName,
      String layerName,
      String sortBy,
      LinkedHashMap<String, SGDKObjectType> fieldDefs,
      String typeFilter
    ) throws Exception {
      this.file = file;
      this.levelName = levelName;
      this.layerName = layerName;
      this.parseJson(file);

      final String baseObjectName = baseId + "_object";

      objects = new ArrayList<>();
      JSONObject level =  this.getLevelById(levelName);
      JSONObject layer = this.getLayerByID(level, this.layerName);
      JSONArray entities = layer.getJSONArray("entityInstances");

      final Map<String, TField> tFields = new HashMap<>();
      // System.out.println(entities.length());

      // get all objects
      for (int i = 0; i < entities.length(); i++ ) {
        JSONObject entity = entities.getJSONObject(i);
        // would be he class name in tiled, I don't see this in LDTK

        // type filter enabled and not matching type ? --> next object
        // if (!StringUtil.isEmpty(typeFilter) && !StringUtil.equals(objectType, typeFilter))
        //   continue;

        // TODO get the type and check the type filter

        // clear field list
        tFields.clear();

        final int index = i;
        final String id = entity.get("iid").toString();
        final String objectName = entity.getString("__identifier");
        final double x = entity.getJSONArray("px").getDouble(0);
        final double y = entity.getJSONArray("px").getDouble(1);
        final double w = entity.getDouble("width");
        final double h = entity.getDouble("height");
        final String visible = "1"; // TODO visible will come from the layer

        String klass = "";

        // custom fields
        JSONArray fieldInstances = entity.getJSONArray("fieldInstances");
        for (int j = 0; j < fieldInstances.length(); j++) {
          JSONObject field = fieldInstances.getJSONObject(j);
          final String name = field.getString("__identifier").toLowerCase();
          final String type = field.getString("__type");
          final String propertyType = field.getString("__type"); // TODO which type is which
          final String value = field.get("__value").toString();

          // deal with all the "exportXYZ" flags
          if (StringUtil.equals(value, "true") && name.startsWith("export")) {
            if (StringUtil.equals(name, "exportposition")) {
              tFields.put("x", new TField("x", TiledObjectType.FLOAT, Double.toString(x)));
              tFields.put("y", new TField("y", TiledObjectType.FLOAT, Double.toString(y)));
            } else if (StringUtil.equals(name, "exportname")) {
              tFields.put("name", new TField("name", TiledObjectType.STRING, objectName));
            } else if (StringUtil.equals(name, "exportsize")) {
              tFields.put("width", new TField("width", TiledObjectType.FLOAT, Double.toString(w)));
              tFields.put("height", new TField("height", TiledObjectType.FLOAT, Double.toString(h)));
            }
          } else if (StringUtil.equals(name, "class")) {
            klass = value;
          } else if ("Bool".equals(type)) {
            // bools need to be 0/1 instead of true/false... I guess
            tFields.put(name, new TField(name, TiledObjectType.fromString(type), StringUtil.equals(value.toLowerCase(), "true") ? "1" : "0"));
          } else if(type.startsWith("LocalEnum.")) {
            // parse out the enum value, then convert to the int value
            String enumName = type.substring(type.lastIndexOf('.') + 1);
            tFields.put(name, new TField(name, TiledObjectType.INT, "" + getEnumValue(enumName, value)));
          } else {
            tFields.put(name, new TField(name, TiledObjectType.fromString(type), value));
          }
        }

        // System.out.println("🎄 " + tFields);

        // create object
        final SObject object = new SObject(index, baseObjectName, klass, x, y);

        // iterate over field definitions (allow good ordering of fields)
        for (String fieldName : fieldDefs.keySet()) {
          // find field declaration
          final TField field = tFields.get(fieldName);

          // we have the field ? --> add it to the object
          if (field != null) {
            object.addField(field.toSField(baseObjectName, fieldDefs.get(fieldName)));
          } else { // field not found ?
            // patch for DA game to fix Tiled export bug
            if (Compiler.DAGame) {
              final int numField = object.fields.size();
              // current field is 'next' and we had a previous 'waitId' field ?
              // --> add 'next' field with NULL value
              if (StringUtil.equals(fieldName, "next") && (numField > 0) && StringUtil.equals(object.fields.get(numField - 1).name, "waitid"))
                object.addField(new SField("next", SGDKObjectType.OBJECT, ""));
            }
          }
        }

        // finally add the object
        objects.add(object);
      }

      // sort objects on tile index (if it exists)
      Collections.sort(objects, new ObjectComparator(sortBy));
    }

    @Override
    public String toString() {
      return "Object layer=" + layerName + " number of object=" + objects.size();
    }

    static class ObjectComparator implements Comparator<SObject> {
      String sortBy;

      ObjectComparator(String sortBy) {
        this.sortBy = sortBy;
      }

      @Override
      public int compare(SObject o1, SObject o2) {
        int result;

        if (StringUtil.isEmpty(sortBy)) {
          // sort first on 'index' field
          result = Long.compare(o1.getFieldLongValue("index"), o2.getFieldLongValue("index"));
          // then sort on 'ind' field
          if (result == 0)
            result = Long.compare(o1.getFieldLongValue("ind"), o2.getFieldLongValue("ind"));
          // then sort on 'tileindex' field
          if (result == 0)
            result = Long.compare(o1.getFieldLongValue("tileIndex"), o2.getFieldLongValue("tileIndex"));
          // then sort on 'id' field
          if (result == 0)
            result = Long.compare(o1.getFieldLongValue("id"), o2.getFieldLongValue("id"));
        } else {
          // sort by user specified field
          result = Long.compare(o1.getFieldLongValue(sortBy), o2.getFieldLongValue(sortBy));
        }
        return result;
      }
    }
  }

  public static class LDTKIntGrid extends LDTKBase {
    public final String file;
    public final String levelName;
    public final String layerName;
    private final JSONObject level;
    private final JSONObject layer;
    private final int gridSize;
    private final int wPx;
    private final int hPx;
    private final int w;
    private final int h;

    public LDTKIntGrid(String baseId, String file, String levelName, String layerName) throws Exception {
      this.file = file;
      this.levelName = levelName;
      this.layerName = layerName;
      this.parseJson(file);

      this.level = this.getLevelById(levelName);
      this.layer = this.getLayerByID(level, this.layerName);

      this.wPx = level.getInt("pxWid");
      this.hPx = level.getInt("pxHei");
      this.gridSize = layer.getInt("__gridSize");
      this.w = wPx / gridSize;
      this.h = hPx / gridSize;
    }

    public ArrayList<Integer> getData() {
      ArrayList<Integer> data = new ArrayList<>();

      final int size = w * h;

      // the grid size may be wrong though
      int[] rawData = this.getIntGridData(layer, size, w, h, file);

      // might be stored as 16px grid, so need to convert to 8px
      return scaleGrid(rawData);
    }

    private int getScale() {
      return gridSize / 8;  // How many 8px tiles per original tile
    }

    public int getScaledW() {
      return w * getScale();
    }

    public int getScaledH() {
      return h * getScale();
    };

    private ArrayList<Integer> scaleGrid(int[] grid) {
      int scale = getScale();
      int newW = getScaledW();
      int newH = getScaledH();
      ArrayList<Integer> outputGrid = new ArrayList<Integer>(getScaledW() * getScaledH());

      for (int i = 0; i < newW * newH; i++) {
        outputGrid.add(0);
      }

      for (int y = 0; y < h; y++) {
        for (int x = 0; x < w; x++) {
          // Get original tile value
          int value = grid[y * w + x];

          // Fill the corresponding scale x scale block of 8px tiles
          for (int dy = 0; dy < scale; dy++) {
            for (int dx = 0; dx < scale; dx++) {
              int newX = x * scale + dx;
              int newY = y * scale + dy;
              int index = newY * newW + newX;
              outputGrid.set(index, value);
            }
          }
        }
      }

      return outputGrid;
    }
  }
}
