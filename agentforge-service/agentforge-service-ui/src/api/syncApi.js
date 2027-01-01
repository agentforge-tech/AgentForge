import request from './knowledgeRequest';

export function fullSync(url, token) {
    return request({
        url: '/api/yuque/fullSync',
        method: 'post',
        params: {
            knowledgeBaseUrl: url,
            token
        }
    });
}

export function getSyncProgress(bookId) {
    return request({
        url: `/api/yuque/syncProgress/${bookId}`,
        method: 'get'
    });
}

/**
 * 目录同步
 * @param {string} url 知识库URL
 * @param {string} uuid 目录UUID
 * @param {string} token 语雀Token
 * @returns {Promise}
 */
export function directorySync(url, uuid, token) {
    return request({
        url: '/api/yuque/directorySync',
        method: 'post',
        params: {
            knowledgeBaseUrl: url,
            uuid: uuid,
            token: token
        }
    })
}