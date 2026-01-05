# LDtk Support for SGDK rescomp

LDtk Support for SGDK's rescomp, without relying on Tiled support

## Features

- maps
- objects
- int grids
- enums

## Example

example resource file `ltdk_resources.res`

```txt
# resource_type    name              ldtk_file            level_identifier  layer_prefix  ts_compression  map_compression
LDTK_MAP           level_0_map       "maps/sample.ldtk"   Level_0           "Terrain"     FAST            FAST

# resource_type    name              ldtk_file            level_id    layer         field_defs                                            sortby         decl_type            type_filter
LDTK_OBJECTS       level_0_spawns    "maps/sample.ldtk"   Level_0     "SpawnPoints" "cmd:u8;data:u16;x:f32;y:f32;"                       "sortby:y"     "SpawnPoint"

# resource_type    name              ldtk_file            ldtk_enum     prefix
LDTK_ENUM          CommandType       "maps/sample.ldtk"   "Cmd"         "CMD_"
LDTK_ENUM          DoorType          "maps/sample.ldtk"   "Door_Type"    ""

#                  name              ldtk_file            level       layer           2D/Flat
LDTK_INTGRID       level_0_collision "maps/sample.ldtk"   Level_0      "Collision"    2D
```

Example output `ltdk_resources.h`

```c
#include <genesis.h>

#ifndef _RES_LDTK_RESOURCES_H_
#define _RES_LDTK_RESOURCES_H_

extern const TileSet level_0_map_tileset0;
extern const MapDefinition level_0_map;
extern const SpawnPoint* level_0_spawns[3];
typedef enum { CMD_SPAWN_ENEMY,CMD_SPAWN_PLAYER,CMD_GO_UP,CMD_GO_RIGHT,CMD_GO_DOWN,CMD_GO_LEFT,CMD_STOP,CMD_SPAWN_DOOR } CommandType;
typedef enum { DOOR_V,DOOR_H } DoorType;
#define LEVEL_0_COLLISION_WIDTH 40
#define LEVEL_0_COLLISION_HEIGHT 452
extern const u8 level_0_collision[452][40];

#endif // _RES_LDTK_RESOURCES_H_
```