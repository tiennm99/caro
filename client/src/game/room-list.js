/**
 * Rules for what the room list offers. Pure.
 * @module room-list
 */

/**
 * @typedef {Object} RoomSummary
 * @property {number} roomId
 * @property {string} roomOwner
 * @property {number} roomClientCount
 * @property {string} roomType - 'PVP' or 'PVE'
 * @property {string} status - 'WAITING', 'PLAYING' or 'FINISHED'
 */

/**
 * @param {RoomSummary} room
 * @returns {boolean}
 */
export function canJoin(room) {
  return room.status === 'WAITING' && room.roomType === 'PVP';
}

/**
 * @param {RoomSummary} room
 * @returns {boolean}
 */
export function canWatch(room) {
  return room.status === 'PLAYING' || room.status === 'FINISHED';
}

/**
 * Order rooms for display: joinable first, then by id. The server sends no
 * particular order.
 * @param {RoomSummary[]} rooms
 * @returns {RoomSummary[]} a new array
 */
export function sortRooms(rooms) {
  return [...rooms].sort((a, b) => (canJoin(b) - canJoin(a)) || (a.roomId - b.roomId));
}
